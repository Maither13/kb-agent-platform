package com.kbplatform.system.controller;

import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.R;
import com.kbplatform.common.exception.BizException;
import com.kbplatform.common.security.JwtUtil;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.SnowflakeId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/system/auth")
public class AuthController {
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public AuthController(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder, JwtUtil jwtUtil) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    public record LoginReq(@NotBlank(message = "用户名不能为空") String username,
                           @NotBlank(message = "密码不能为空") String password) {}

    public record RegisterReq(@NotBlank String username, @NotBlank String password, @NotBlank String nickname, String email) {}

    @PostMapping("/login")
    public R<Map<String, Object>> login(@Valid @RequestBody LoginReq req) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, username, password_hash, nickname, email, phone, dept_id, status FROM sys_user WHERE username = ?",
                req.username().trim());
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        Map<String, Object> user = rows.get(0);
        int status = ((Number) user.get("status")).intValue();
        if (status != 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }
        String hash = String.valueOf(user.get("password_hash"));
        if (!passwordEncoder.matches(req.password(), hash)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        Long userId = ((Number) user.get("id")).longValue();
        String username = String.valueOf(user.get("username"));
        String nickname = String.valueOf(user.get("nickname"));

        List<Map<String, Object>> roles = jdbcTemplate.queryForList("""
                SELECT r.id, r.role_code, r.role_name
                FROM sys_role r
                JOIN sys_user_role ur ON ur.role_id = r.id
                WHERE ur.user_id = ? AND r.status = 1
                """, userId);
        List<Long> roleIds = roles.stream().map(m -> ((Number) m.get("id")).longValue()).toList();
        List<String> roleCodes = roles.stream().map(m -> String.valueOf(m.get("role_code"))).toList();
        String token = jwtUtil.createToken(userId, username, nickname, roleIds, roleCodes);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("token", token);
        resp.put("expiresIn", jwtUtil.getTtlSeconds());
        resp.put("user", Map.of(
                "id", userId,
                "username", username,
                "nickname", nickname,
                "email", Objects.toString(user.get("email"), ""),
                "roleIds", roleIds.stream().map(String::valueOf).toList(),
                "roleCodes", roleCodes,
                "roles", roles.stream().map(m -> Map.of(
                        "id", String.valueOf(m.get("id")),
                        "roleCode", String.valueOf(m.get("role_code")),
                        "roleName", String.valueOf(m.get("role_name"))
                )).toList()
        ));
        return R.ok(resp);
    }

    @PostMapping("/register")
    public R<Map<String, Object>> register(@Valid @RequestBody RegisterReq req) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM sys_user WHERE username = ?", Integer.class, req.username().trim());
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.CONFLICT, "用户名已存在");
        }
        long userId = SnowflakeId.nextId();
        jdbcTemplate.update(
                "INSERT INTO sys_user (id, username, password_hash, nickname, email, dept_id, status) VALUES (?, ?, ?, ?, ?, ?, 1)",
                userId, req.username().trim(), passwordEncoder.encode(req.password()), req.nickname().trim(),
                req.email(), 103L);
        // Default employee role (id=3)
        jdbcTemplate.update("INSERT INTO sys_user_role (id, user_id, role_id) VALUES (?, ?, ?)",
                SnowflakeId.nextId(), userId, 3L);
        return R.ok(Map.of("id", String.valueOf(userId), "username", req.username().trim()));
    }

    @PostMapping("/logout")
    public R<Void> logout() {
        return R.ok();
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        UserPrincipal p = UserContext.require();
        Map<String, Object> user = jdbcTemplate.queryForMap(
                "SELECT id, username, nickname, email, phone, dept_id FROM sys_user WHERE id = ?", p.userId());
        List<String> perms = loadPermissions(p.roleIds(), p.isAdmin());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", String.valueOf(user.get("id")));
        out.put("username", user.get("username"));
        out.put("nickname", user.get("nickname"));
        out.put("email", Objects.toString(user.get("email"), ""));
        out.put("phone", Objects.toString(user.get("phone"), ""));
        out.put("roleIds", p.roleIds().stream().map(String::valueOf).toList());
        out.put("roleCodes", p.roleCodes());
        out.put("perms", perms);
        return R.ok(out);
    }

    @GetMapping("/menus")
    public R<Map<String, Object>> menus() {
        UserPrincipal p = UserContext.require();
        List<Map<String, Object>> flat;
        if (p.isAdmin()) {
            flat = jdbcTemplate.queryForList(
                    "SELECT id, parent_id, menu_name, menu_type, path, component, perms, icon, sort_order, visible FROM sys_menu WHERE status = 1 ORDER BY sort_order, id");
        } else if (p.roleIds().isEmpty()) {
            flat = List.of();
        } else {
            String placeholders = String.join(",", Collections.nCopies(p.roleIds().size(), "?"));
            String sql = """
                    SELECT DISTINCT m.id, m.parent_id, m.menu_name, m.menu_type, m.path, m.component, m.perms, m.icon, m.sort_order, m.visible
                    FROM sys_menu m
                    JOIN sys_role_menu rm ON rm.menu_id = m.id
                    WHERE m.status = 1 AND rm.role_id IN (%s)
                    ORDER BY m.sort_order, m.id
                    """.formatted(placeholders);
            flat = jdbcTemplate.queryForList(sql, p.roleIds().toArray());
        }

        List<String> perms = flat.stream()
                .map(m -> Objects.toString(m.get("perms"), ""))
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();

        List<Map<String, Object>> routeRows = flat.stream()
                .filter(m -> !"BUTTON".equals(String.valueOf(m.get("menu_type"))))
                .toList();

        return R.ok(Map.of(
                "menus", buildTree(routeRows, 0L),
                "perms", perms
        ));
    }

    private List<String> loadPermissions(List<Long> roleIds, boolean isAdmin) {
        if (isAdmin) {
            return jdbcTemplate.queryForList(
                    "SELECT DISTINCT perms FROM sys_menu WHERE status = 1 AND perms IS NOT NULL AND perms <> ''", String.class);
        }
        if (roleIds.isEmpty()) return List.of();
        String placeholders = String.join(",", Collections.nCopies(roleIds.size(), "?"));
        return jdbcTemplate.queryForList("""
                SELECT DISTINCT m.perms FROM sys_menu m
                JOIN sys_role_menu rm ON rm.menu_id = m.id
                WHERE m.status = 1 AND m.perms IS NOT NULL AND m.perms <> '' AND rm.role_id IN (%s)
                """.formatted(placeholders), String.class, roleIds.toArray());
    }

    private List<Map<String, Object>> buildTree(List<Map<String, Object>> rows, long parentId) {
        List<Map<String, Object>> tree = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            long pid = ((Number) r.get("parent_id")).longValue();
            if (pid == parentId) {
                long id = ((Number) r.get("id")).longValue();
                Map<String, Object> node = new LinkedHashMap<>();
                node.put("id", String.valueOf(id));
                node.put("parentId", String.valueOf(pid));
                node.put("menuName", r.get("menu_name"));
                node.put("menuType", r.get("menu_type"));
                node.put("path", Objects.toString(r.get("path"), ""));
                node.put("component", Objects.toString(r.get("component"), ""));
                node.put("perms", Objects.toString(r.get("perms"), ""));
                node.put("icon", Objects.toString(r.get("icon"), ""));
                node.put("sortOrder", r.get("sort_order"));
                node.put("visible", ((Number) r.get("visible")).intValue() == 1);
                List<Map<String, Object>> children = buildTree(rows, id);
                if (!children.isEmpty()) {
                    node.put("children", children);
                }
                tree.add(node);
            }
        }
        return tree;
    }
}
