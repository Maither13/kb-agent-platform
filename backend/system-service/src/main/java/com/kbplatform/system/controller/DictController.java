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
@RequestMapping("/api/system/dicts")
public class DictController {
    private final JdbcTemplate jdbcTemplate;

    public DictController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record DictTypeReq(@NotBlank String dictName, @NotBlank String dictType, String remark) {}
    public record DictDataReq(@NotBlank String dictType, @NotBlank String dictLabel, @NotBlank String dictValue,
                              Integer sortOrder, String tagType, Integer status) {}

    @GetMapping("/types")
    public R<List<Map<String, Object>>> types() {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, dict_name, dict_type, remark, status, created_at FROM sys_dict_type ORDER BY id ASC");
        return R.ok(rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("dictName", r.get("dict_name"));
            m.put("dictType", r.get("dict_type"));
            m.put("remark", Objects.toString(r.get("remark"), ""));
            m.put("status", r.get("status"));
            return m;
        }).toList());
    }

    @PostMapping("/types")
    @OperLog(module = "字典管理", action = "新增字典类型")
    public R<Map<String, String>> createType(@Valid @RequestBody DictTypeReq req) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        long id = SnowflakeId.nextId();
        jdbcTemplate.update("INSERT INTO sys_dict_type (id, dict_name, dict_type, remark, status) VALUES (?, ?, ?, ?, 1)",
                id, req.dictName().trim(), req.dictType().trim(), req.remark());
        return R.ok(Map.of("id", String.valueOf(id)));
    }

    @GetMapping("/by-type/{dictType}")
    public R<List<Map<String, Object>>> byType(@PathVariable String dictType) {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, dict_type, dict_label, dict_value, sort_order, tag_type, status FROM sys_dict_data WHERE dict_type = ? ORDER BY sort_order, id",
                dictType);
        return R.ok(rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("dictType", r.get("dict_type"));
            m.put("dictLabel", r.get("dict_label"));
            m.put("dictValue", r.get("dict_value"));
            m.put("sortOrder", r.get("sort_order"));
            m.put("tagType", Objects.toString(r.get("tag_type"), "info"));
            m.put("status", r.get("status"));
            return m;
        }).toList());
    }

    @PostMapping("/data")
    @OperLog(module = "字典管理", action = "新增字典项")
    public R<Map<String, String>> createData(@Valid @RequestBody DictDataReq req) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        long id = SnowflakeId.nextId();
        jdbcTemplate.update("INSERT INTO sys_dict_data (id, dict_type, dict_label, dict_value, sort_order, tag_type, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, req.dictType().trim(), req.dictLabel().trim(), req.dictValue().trim(),
                req.sortOrder() == null ? 0 : req.sortOrder(), req.tagType(), req.status() == null ? 1 : req.status());
        return R.ok(Map.of("id", String.valueOf(id)));
    }

    @DeleteMapping("/data/{id}")
    @OperLog(module = "字典管理", action = "删除字典项")
    public R<Void> deleteData(@PathVariable Long id) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        jdbcTemplate.update("DELETE FROM sys_dict_data WHERE id = ?", id);
        return R.ok();
    }
}
