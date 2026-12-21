package com.kbplatform.system.controller;

import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.R;
import com.kbplatform.common.constant.SecurityConstants;
import com.kbplatform.common.constant.ToolConstants;
import com.kbplatform.common.exception.BizException;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.system.aop.OperLog;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/system/roles")
public class RoleController {
    private final JdbcTemplate jdbcTemplate;

    public RoleController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record RoleReq(@NotBlank String roleCode, @NotBlank String roleName, String description, Integer status) {}
    public record AssignMenusReq(List<Long> menuIds) {}
    public record AiPermsReq(List<Long> kbIds, List<String> tools) {}

    @GetMapping
    public R<List<Map<String, Object>>> list() {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, role_code, role_name, description, status, created_at FROM sys_role ORDER BY id ASC");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            long rid = ((Number) r.get("id")).longValue();
            List<Long> menuIds = jdbcTemplate.queryForList(
                    "SELECT menu_id FROM sys_role_menu WHERE role_id = ?", Long.class, rid);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", String.valueOf(rid));
            item.put("roleCode", r.get("role_code"));
            item.put("roleName", r.get("role_name"));
            item.put("description", Objects.toString(r.get("description"), ""));
            item.put("status", r.get("status"));
            item.put("menuIds", menuIds.stream().map(String::valueOf).toList());
            item.put("createdAt", String.valueOf(r.get("created_at")));
            out.add(item);
        }
        return R.ok(out);
    }

    @PostMapping
    @OperLog(module = "角色管理", action = "新增角色")
    public R<Map<String, String>> create(@Valid @RequestBody RoleReq req) {
        if (!UserContext.require().isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可管理角色");
        }
        long id = SnowflakeId.nextId();
        jdbcTemplate.update(
                "INSERT INTO sys_role (id, role_code, role_name, description, status) VALUES (?, ?, ?, ?, ?)",
                id, req.roleCode().trim(), req.roleName().trim(), req.description(), req.status() == null ? 1 : req.status());
        return R.ok(Map.of("id", String.valueOf(id)));
    }

    @PutMapping("/{id}")
    @OperLog(module = "角色管理", action = "修改角色")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody RoleReq req) {
        if (!UserContext.require().isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可管理角色");
        }
        jdbcTemplate.update(
                "UPDATE sys_role SET role_code=?, role_name=?, description=?, status=? WHERE id=?",
                req.roleCode().trim(), req.roleName().trim(), req.description(), req.status() == null ? 1 : req.status(), id);
        return R.ok();
    }

    @PutMapping("/{id}/menus")
    @Transactional
    @OperLog(module = "角色管理", action = "分配菜单权限")
    public R<Void> assignMenus(@PathVariable Long id, @RequestBody AssignMenusReq req) {
        if (!UserContext.require().isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可分配权限");
        }
        jdbcTemplate.update("DELETE FROM sys_role_menu WHERE role_id = ?", id);
        if (req.menuIds() != null) {
            for (Long mid : req.menuIds().stream().distinct().toList()) {
                jdbcTemplate.update("INSERT INTO sys_role_menu (id, role_id, menu_id) VALUES (?, ?, ?)",
                        SnowflakeId.nextId(), id, mid);
            }
        }
        return R.ok();
    }

    @GetMapping("/{id}/ai-perms")
    public R<Map<String, Object>> getAiPerms(@PathVariable Long id) {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT resource_type, resource_key FROM sys_role_ai_perm WHERE role_id = ?", id);
        List<String> kbIds = new ArrayList<>();
        List<String> tools = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            if (SecurityConstants.PERM_TYPE_KB.equalsIgnoreCase(String.valueOf(r.get("resource_type")))) {
                kbIds.add(String.valueOf(r.get("resource_key")));
            } else {
                tools.add(String.valueOf(r.get("resource_key")));
            }
        }
        return R.ok(Map.of("kbIds", kbIds, "tools", tools));
    }

    @PutMapping("/{id}/ai-perms")
    @Transactional
    @OperLog(module = "AI权限", action = "配置角色知识库与Tool白名单")
    public R<Void> saveAiPerms(@PathVariable Long id, @RequestBody AiPermsReq req) {
        if (!UserContext.require().isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可配置 AI 权限");
        }
        Set<String> validTools = new HashSet<>(ToolConstants.ALL_TOOLS.stream().map(ToolConstants.ToolMeta::toolName).toList());
        jdbcTemplate.update("DELETE FROM sys_role_ai_perm WHERE role_id = ?", id);
        if (req.kbIds() != null) {
            for (Long kbId : req.kbIds().stream().distinct().toList()) {
                jdbcTemplate.update(
                        "INSERT INTO sys_role_ai_perm (id, role_id, resource_type, resource_key) VALUES (?, ?, ?, ?)",
                        SnowflakeId.nextId(), id, SecurityConstants.PERM_TYPE_KB, String.valueOf(kbId));
            }
        }
        if (req.tools() != null) {
            for (String tool : req.tools().stream().distinct().toList()) {
                if (!validTools.contains(tool)) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "未知工具标识: " + tool);
                }
                jdbcTemplate.update(
                        "INSERT INTO sys_role_ai_perm (id, role_id, resource_type, resource_key) VALUES (?, ?, ?, ?)",
                        SnowflakeId.nextId(), id, SecurityConstants.PERM_TYPE_TOOL, tool);
            }
        }
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperLog(module = "角色管理", action = "删除角色")
    public R<Void> delete(@PathVariable Long id) {
        if (!UserContext.require().isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可删除角色");
        }
        if (id <= 3L) {
            throw new BizException(ErrorCode.BAD_REQUEST, "内置角色不允许删除");
        }
        jdbcTemplate.update("DELETE FROM sys_role_menu WHERE role_id = ?", id);
        jdbcTemplate.update("DELETE FROM sys_role_ai_perm WHERE role_id = ?", id);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE role_id = ?", id);
        jdbcTemplate.update("DELETE FROM sys_role WHERE id = ?", id);
        return R.ok();
    }
}
