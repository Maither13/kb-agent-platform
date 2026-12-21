package com.kbplatform.system.controller;

import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.R;
import com.kbplatform.common.exception.BizException;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.system.aop.OperLog;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/system/menus")
public class MenuController {
    private final JdbcTemplate jdbcTemplate;

    public MenuController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record MenuReq(Long parentId, @NotBlank String menuName, @NotBlank String menuType,
                          String path, String component, String perms, String icon, Integer sortOrder, Integer visible) {}

    @GetMapping
    public R<List<Map<String, Object>>> tree() {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, parent_id, menu_name, menu_type, path, component, perms, icon, sort_order, visible, status FROM sys_menu ORDER BY sort_order, id");
        return R.ok(buildTree(rows, 0L));
    }

    @PostMapping
    @OperLog(module = "菜单管理", action = "新增菜单")
    public R<Map<String, String>> create(@Valid @RequestBody MenuReq req) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        long id = SnowflakeId.nextId();
        jdbcTemplate.update("""
                INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort_order, visible, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                """, id, req.parentId() == null ? 0L : req.parentId(), req.menuName().trim(), req.menuType(),
                req.path(), req.component(), req.perms(), req.icon(),
                req.sortOrder() == null ? 0 : req.sortOrder(), req.visible() == null ? 1 : req.visible());
        return R.ok(Map.of("id", String.valueOf(id)));
    }

    @PutMapping("/{id}")
    @OperLog(module = "菜单管理", action = "修改菜单")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody MenuReq req) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        jdbcTemplate.update("""
                UPDATE sys_menu SET parent_id=?, menu_name=?, menu_type=?, path=?, component=?, perms=?, icon=?, sort_order=?, visible=? WHERE id=?
                """, req.parentId() == null ? 0L : req.parentId(), req.menuName().trim(), req.menuType(),
                req.path(), req.component(), req.perms(), req.icon(),
                req.sortOrder() == null ? 0 : req.sortOrder(), req.visible() == null ? 1 : req.visible(), id);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @OperLog(module = "菜单管理", action = "删除菜单")
    public R<Void> delete(@PathVariable Long id) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        jdbcTemplate.update("DELETE FROM sys_role_menu WHERE menu_id = ?", id);
        jdbcTemplate.update("DELETE FROM sys_menu WHERE id = ?", id);
        return R.ok();
    }

    private List<Map<String, Object>> buildTree(List<Map<String, Object>> rows, long parentId) {
        List<Map<String, Object>> list = new ArrayList<>();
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
                node.put("visible", r.get("visible"));
                node.put("status", r.get("status"));
                List<Map<String, Object>> children = buildTree(rows, id);
                if (!children.isEmpty()) node.put("children", children);
                list.add(node);
            }
        }
        return list;
    }
}
