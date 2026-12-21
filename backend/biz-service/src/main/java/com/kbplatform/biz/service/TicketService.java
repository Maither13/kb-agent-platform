package com.kbplatform.biz.service;

import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.PageResult;
import com.kbplatform.common.dto.SharedDtos.AssignTicketCmd;
import com.kbplatform.common.dto.SharedDtos.CreateTicketCmd;
import com.kbplatform.common.dto.SharedDtos.TicketDTO;
import com.kbplatform.common.exception.BizException;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.SnowflakeId;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class TicketService {
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> VALID_STATUS = Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED");

    private final JdbcTemplate jdbcTemplate;

    public TicketService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public TicketDTO create(CreateTicketCmd cmd, UserPrincipal creator) {
        if (cmd.title() == null || cmd.title().isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "工单标题不能为空");
        }
        String dayPrefix = "TK" + LocalDate.now().format(DAY_FMT);
        Integer todayCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM biz_ticket WHERE ticket_no LIKE ?", Integer.class, dayPrefix + "%");
        int seq = (todayCount == null ? 0 : todayCount) + 1;
        String ticketNo = dayPrefix + String.format("%03d", seq);
        // Ensure uniqueness on rare concurrent race
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM biz_ticket WHERE ticket_no = ?", Integer.class, ticketNo);
        if (exists != null && exists > 0) {
            ticketNo = dayPrefix + String.format("%03d", seq + 100 + new Random().nextInt(800));
        }

        long id = SnowflakeId.nextId();
        String category = (cmd.category() == null || cmd.category().isBlank()) ? "IT_SUPPORT" : cmd.category().trim();
        String priority = (cmd.priority() == null || cmd.priority().isBlank()) ? "MEDIUM" : cmd.priority().trim();
        String sourceType = (cmd.sourceType() == null || cmd.sourceType().isBlank()) ? "MANUAL" : cmd.sourceType().trim();
        String desc = (cmd.description() == null || cmd.description().isBlank()) ? cmd.title() : cmd.description();

        jdbcTemplate.update("""
                INSERT INTO biz_ticket
                (id, ticket_no, title, description, category, priority, status, creator_id, creator_name, source_session_id, source_type)
                VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?)
                """, id, ticketNo, cmd.title().trim(), desc, category, priority,
                creator.userId(), displayName(creator), cmd.sourceSessionId(), sourceType);

        writeLog(id, ticketNo, "CREATE", null, "OPEN", creator.userId(), displayName(creator),
                "AGENT".equalsIgnoreCase(sourceType) ? "由 AI Agent 自动创建工单" : "用户手动创建工单");
        return getByIdInternal(id);
    }

    public PageResult<TicketDTO> list(UserPrincipal user, String status, String category, boolean mineOnly, int pageNum, int pageSize) {
        int offset = Math.max(0, (pageNum - 1) * pageSize);
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (mineOnly || !user.isSupervisorOrAdmin()) {
            where.append(" AND (creator_id = ? OR assignee_id = ?) ");
            params.add(user.userId());
            params.add(user.userId());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ? ");
            params.add(status.trim().toUpperCase(Locale.ROOT));
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND category = ? ");
            params.add(category.trim());
        }
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM biz_ticket" + where, Long.class, params.toArray());
        params.add(pageSize);
        params.add(offset);
        List<TicketDTO> records = jdbcTemplate.query(
                "SELECT * FROM biz_ticket" + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, i) -> mapRow(rs), params.toArray());
        return PageResult.of(total == null ? 0 : total, pageNum, pageSize, records);
    }

    public TicketDTO getByTicketNoAuthorized(String ticketNo, UserPrincipal user) {
        List<TicketDTO> list = jdbcTemplate.query("SELECT * FROM biz_ticket WHERE ticket_no = ?", (rs, i) -> mapRow(rs), ticketNo.trim());
        if (list.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "工单不存在: " + ticketNo);
        }
        TicketDTO t = list.get(0);
        boolean canView = user.isSupervisorOrAdmin()
                || Objects.equals(t.creatorId(), user.userId())
                || Objects.equals(t.assigneeId(), user.userId());
        if (!canView) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看他人工单: " + ticketNo);
        }
        return t;
    }

    public List<Map<String, Object>> logs(Long ticketId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, ticket_id, ticket_no, action, from_status, to_status, operator_id, operator_name, remark, created_at FROM biz_ticket_log WHERE ticket_id = ? ORDER BY created_at DESC, id DESC",
                ticketId);
        return rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("ticketNo", r.get("ticket_no"));
            m.put("action", r.get("action"));
            m.put("fromStatus", Objects.toString(r.get("from_status"), ""));
            m.put("toStatus", Objects.toString(r.get("to_status"), ""));
            m.put("operatorName", r.get("operator_name"));
            m.put("remark", Objects.toString(r.get("remark"), ""));
            m.put("createdAt", String.valueOf(r.get("created_at")));
            return m;
        }).toList();
    }

    @Transactional
    public TicketDTO assign(AssignTicketCmd cmd, UserPrincipal operator) {
        if (!operator.isSupervisorOrAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅客服主管或管理员可指派工单");
        }
        List<TicketDTO> list = jdbcTemplate.query("SELECT * FROM biz_ticket WHERE ticket_no = ?", (rs, i) -> mapRow(rs), cmd.ticketNo().trim());
        if (list.isEmpty()) throw new BizException(ErrorCode.NOT_FOUND, "工单不存在: " + cmd.ticketNo());
        TicketDTO t = list.get(0);

        String assigneeName = cmd.assigneeName();
        if (assigneeName == null || assigneeName.isBlank()) {
            List<String> names = jdbcTemplate.queryForList("SELECT nickname FROM sys_user WHERE id = ?", String.class, cmd.assigneeId());
            assigneeName = names.isEmpty() ? ("用户" + cmd.assigneeId()) : names.get(0);
        }
        String newStatus = "OPEN".equals(t.status()) ? "IN_PROGRESS" : t.status();
        jdbcTemplate.update("UPDATE biz_ticket SET assignee_id = ?, assignee_name = ?, status = ? WHERE id = ?",
                cmd.assigneeId(), assigneeName, newStatus, t.id());
        writeLog(t.id(), t.ticketNo(), "ASSIGN", t.status(), newStatus, operator.userId(), displayName(operator),
                "指派给 " + assigneeName + (cmd.reason() == null || cmd.reason().isBlank() ? "" : "（" + cmd.reason() + "）"));
        return getByIdInternal(t.id());
    }

    @Transactional
    public TicketDTO changeStatus(Long ticketId, String targetStatus, String remark, UserPrincipal operator) {
        String next = targetStatus.trim().toUpperCase(Locale.ROOT);
        if (!VALID_STATUS.contains(next)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法工单状态: " + next);
        }
        TicketDTO t = getByIdInternal(ticketId);
        boolean allowed = operator.isSupervisorOrAdmin()
                || Objects.equals(t.assigneeId(), operator.userId())
                || (Objects.equals(t.creatorId(), operator.userId()) && "CLOSED".equals(next));
        if (!allowed) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权变更该工单状态");
        }
        if ("RESOLVED".equals(next)) {
            jdbcTemplate.update("UPDATE biz_ticket SET status = ?, resolved_at = CURRENT_TIMESTAMP WHERE id = ?", next, ticketId);
        } else {
            jdbcTemplate.update("UPDATE biz_ticket SET status = ? WHERE id = ?", next, ticketId);
        }
        writeLog(t.id(), t.ticketNo(), "STATUS_CHANGE", t.status(), next, operator.userId(), displayName(operator),
                remark == null || remark.isBlank() ? "状态流转" : remark);
        return getByIdInternal(ticketId);
    }

    private TicketDTO getByIdInternal(Long id) {
        List<TicketDTO> list = jdbcTemplate.query("SELECT * FROM biz_ticket WHERE id = ?", (rs, i) -> mapRow(rs), id);
        if (list.isEmpty()) throw new BizException(ErrorCode.NOT_FOUND, "工单不存在");
        return list.get(0);
    }

    private void writeLog(Long ticketId, String ticketNo, String action, String from, String to,
                          Long opId, String opName, String remark) {
        jdbcTemplate.update("""
                INSERT INTO biz_ticket_log (id, ticket_id, ticket_no, action, from_status, to_status, operator_id, operator_name, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, SnowflakeId.nextId(), ticketId, ticketNo, action, from, to, opId, opName, remark);
    }

    private String displayName(UserPrincipal p) {
        return (p.nickname() != null && !p.nickname().isBlank()) ? p.nickname() : p.username();
    }

    private TicketDTO mapRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        long assigneeId = rs.getLong("assignee_id");
        Long assignee = rs.wasNull() ? null : assigneeId;
        long srcSession = rs.getLong("source_session_id");
        Long session = rs.wasNull() ? null : srcSession;
        return new TicketDTO(
                rs.getLong("id"),
                rs.getString("ticket_no"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("category"),
                rs.getString("priority"),
                rs.getString("status"),
                rs.getLong("creator_id"),
                rs.getString("creator_name"),
                assignee,
                rs.getString("assignee_name"),
                session,
                rs.getString("source_type"),
                String.valueOf(rs.getTimestamp("created_at")),
                String.valueOf(rs.getTimestamp("updated_at"))
        );
    }
}
