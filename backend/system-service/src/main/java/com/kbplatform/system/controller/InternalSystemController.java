package com.kbplatform.system.controller;

import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.R;
import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.constant.ToolConstants;
import com.kbplatform.common.dto.SharedDtos.AiPermSummaryDTO;
import com.kbplatform.common.dto.SharedDtos.ModelConfigDTO;
import com.kbplatform.common.exception.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/internal")
public class InternalSystemController {
    private final JdbcTemplate jdbcTemplate;
    private final String internalToken;

    public InternalSystemController(
            JdbcTemplate jdbcTemplate,
            @Value("${app.internal-token:kb-internal-dev-token-change-in-prod}") String internalToken) {
        this.jdbcTemplate = jdbcTemplate;
        this.internalToken = internalToken;
    }

    private void checkToken(String token) {
        if (internalToken != null && !internalToken.isBlank() && !internalToken.equals(token)) {
            throw new BizException(ErrorCode.FORBIDDEN, "内部调用凭证无效");
        }
    }

    @GetMapping("/ai-perms")
    public R<AiPermSummaryDTO> getAiPerms(
            @RequestHeader(value = SecurityConstants.HEADER_INTERNAL_TOKEN, required = false) String token,
            @RequestParam(value = "roleIds", required = false, defaultValue = "") String roleIdsCsv,
            @RequestParam(value = "roleCodes", required = false, defaultValue = "") String roleCodesCsv) {
        checkToken(token);
        if (roleCodesCsv.contains(SecurityConstants.ROLE_ADMIN)) {
            List<Long> allKbs = jdbcTemplate.queryForList("SELECT id FROM kb_base WHERE status = 1", Long.class);
            List<String> allTools = ToolConstants.ALL_TOOLS.stream().map(ToolConstants.ToolMeta::toolName).toList();
            return R.ok(new AiPermSummaryDTO(allKbs, allTools));
        }
        List<Long> roleIds = Arrays.stream(roleIdsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::parseLong)
                .toList();
        if (roleIds.isEmpty()) {
            return R.ok(new AiPermSummaryDTO(List.of(), List.of()));
        }
        String ph = String.join(",", Collections.nCopies(roleIds.size(), "?"));
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT DISTINCT resource_type, resource_key FROM sys_role_ai_perm WHERE role_id IN (" + ph + ")",
                roleIds.toArray());
        List<Long> kbs = new ArrayList<>();
        List<String> tools = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            String type = String.valueOf(r.get("resource_type"));
            String key = String.valueOf(r.get("resource_key"));
            if (SecurityConstants.PERM_TYPE_KB.equalsIgnoreCase(type)) {
                try {
                    kbs.add(Long.parseLong(key));
                } catch (NumberFormatException ignored) {}
            } else if (SecurityConstants.PERM_TYPE_TOOL.equalsIgnoreCase(type)) {
                tools.add(key);
            }
        }
        return R.ok(new AiPermSummaryDTO(kbs.stream().distinct().toList(), tools.stream().distinct().toList()));
    }

    @GetMapping("/models/active")
    public R<List<ModelConfigDTO>> activeModels(
            @RequestHeader(value = SecurityConstants.HEADER_INTERNAL_TOKEN, required = false) String token,
            @RequestParam(value = "purpose", defaultValue = "CHAT") String purpose) {
        checkToken(token);
        List<ModelConfigDTO> list = jdbcTemplate.query("""
                SELECT id, config_name, provider, base_url, api_key_ref, model_name, purpose,
                       timeout_seconds, temperature, weight, is_default, status
                FROM ai_model_config
                WHERE purpose = ? AND status = 1
                ORDER BY is_default DESC, weight DESC, id ASC
                """, (rs, i) -> new ModelConfigDTO(
                rs.getLong("id"),
                rs.getString("config_name"),
                rs.getString("provider"),
                rs.getString("base_url"),
                rs.getString("api_key_ref"),
                rs.getString("model_name"),
                rs.getString("purpose"),
                rs.getInt("timeout_seconds"),
                rs.getDouble("temperature"),
                rs.getInt("weight"),
                rs.getInt("is_default") == 1,
                rs.getInt("status") == 1
        ), purpose.toUpperCase(Locale.ROOT));
        return R.ok(list);
    }

    @GetMapping("/users/assignees")
    public R<List<Map<String, Object>>> assignees(
            @RequestHeader(value = SecurityConstants.HEADER_INTERNAL_TOKEN, required = false) String token) {
        checkToken(token);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT DISTINCT u.id, u.username, u.nickname
                FROM sys_user u
                WHERE u.status = 1
                ORDER BY u.id
                """);
        return R.ok(rows);
    }
}
