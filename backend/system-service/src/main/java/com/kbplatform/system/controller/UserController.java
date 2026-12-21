package com.kbplatform.system.controller;

import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.PageResult;
import com.kbplatform.common.api.R;
import com.kbplatform.common.exception.BizException;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.system.aop.OperLog;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/system/users")
public class UserController {
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public UserController(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    public record UserCreateReq(@NotBlank String username, @NotBlank String password, @NotBlank String nickname,
                                String email, String phone, Long deptId, List<Long> roleIds) {}

    public record UserUpdateReq(@NotBlank String nickname, String email, String phone, Long deptId,
                                Integer status, List<Long> roleIds) {}

    @GetMapping
    public R<PageResult<Map<String, Object>>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        UserContext.require();
        int offset = Math.max(0, (pageNum - 1) * pageSize);
        String where = "";
        List<Object> params = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where = " WHERE u.username LIKE ? OR u.nickname LIKE ? ";
            String kw = "%" + keyword.trim() + "%";
            params.add(kw);
            params.add(kw);
        }
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM sys_user u" + where, Long.class, params.toArray());
        params.add(pageSize);
        params.add(offset);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT u.id, u.username, u.nickname, u.email, u.phone, u.dept_id, d.dept_name, u.status, u.created_at
                FROM sys_user u
                LEFT JOIN sys_dept d ON d.id = u.dept_id
                """ + where + " ORDER BY u.id ASC LIMIT ? OFFSET ?", params.toArray());

        List<Map<String, Object>> records = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            long uid = ((Number) r.get("id")).longValue();
            List<Map<String, Object>> roles = jdbcTemplate.queryForList("""
                    SELECT r.id, r.role_code, r.role_name FROM sys_role r
                    JOIN sys_user_role ur ON ur.role_id = r.id WHERE ur.user_id = ?
                    """, uid);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", String.valueOf(uid));
            item.put("username", r.get("username"));
            item.put("nickname", r.get("nickname"));
            item.put("email", Objects.toString(r.get("email"), ""));
            item.put("phone", Objects.toString(r.get("phone"), ""));
            item.put("deptId", r.get("dept_id") == null ? null : String.valueOf(r.get("dept_id")));
            item.put("deptName", Objects.toString(r.get("dept_name"), ""));
            item.put("status", r.get("status"));
            item.put("createdAt", String.valueOf(r.get("created_at")));
            item.put("roleIds", roles.stream().map(m -> String.valueOf(m.get("id"))).toList());
            item.put("roleNames", roles.stream().map(m -> String.valueOf(m.get("role_name"))).toList());
            records.add(item);
        }
        return R.ok(PageResult.of(total == null ? 0 : total, pageNum, pageSize, records));
    }

    @GetMapping("/options")
    public R<List<Map<String, Object>>> options() {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, username, nickname FROM sys_user WHERE status = 1 ORDER BY id");
        return R.ok(rows.stream().map(r -> Map.<String, Object>of(
                "id", String.valueOf(r.get("id")),
                "username", r.get("username"),
                "nickname", r.get("nickname")
        )).toList());
    }

    @PostMapping
    @Transactional
    @OperLog(module = "用户管理", action = "新增用户")
    public R<Map<String, String>> create(@Valid @RequestBody UserCreateReq req) {
        if (!UserContext.require().isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可创建用户");
        }
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM sys_user WHERE username = ?", Integer.class, req.username().trim());
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "用户名已存在");
        }
        long id = SnowflakeId.nextId();
        jdbcTemplate.update(
                "INSERT INTO sys_user (id, username, password_hash, nickname, email, phone, dept_id, status) VALUES (?, ?, ?, ?, ?, ?, ?, 1)",
                id, req.username().trim(), passwordEncoder.encode(req.password()), req.nickname().trim(),
                req.email(), req.phone(), req.deptId() == null ? 103L : req.deptId());
        if (req.roleIds() != null) {
            for (Long rid : req.roleIds()) {
                jdbcTemplate.update("INSERT INTO sys_user_role (id, user_id, role_id) VALUES (?, ?, ?)",
                        SnowflakeId.nextId(), id, rid);
            }
        }
        return R.ok(Map.of("id", String.valueOf(id)));
    }

    @PutMapping("/{id}")
    @Transactional
    @OperLog(module = "用户管理", action = "修改用户")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody UserUpdateReq req) {
        if (!UserContext.require().isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可修改用户");
        }
        jdbcTemplate.update(
                "UPDATE sys_user SET nickname=?, email=?, phone=?, dept_id=?, status=? WHERE id=?",
                req.nickname().trim(), req.email(), req.phone(), req.deptId(), req.status() == null ? 1 : req.status(), id);
        if (req.roleIds() != null) {
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", id);
            for (Long rid : req.roleIds()) {
                jdbcTemplate.update("INSERT INTO sys_user_role (id, user_id, role_id) VALUES (?, ?, ?)",
                        SnowflakeId.nextId(), id, rid);
            }
        }
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperLog(module = "用户管理", action = "删除用户")
    public R<Void> delete(@PathVariable Long id) {
        if (!UserContext.require().isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可删除用户");
        }
        if (id == 1L) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不允许删除内置超级管理员");
        }
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", id);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", id);
        return R.ok();
    }
}
