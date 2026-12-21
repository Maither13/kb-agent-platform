package com.kbplatform.system.controller;

import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.R;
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
@RequestMapping("/api/system")
public class ModelConfigController {
    private final JdbcTemplate jdbcTemplate;

    public ModelConfigController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record ModelReq(@NotBlank String configName, @NotBlank String provider, @NotBlank String baseUrl,
                           String apiKeyRef, @NotBlank String modelName, @NotBlank String purpose,
                           Integer timeoutSeconds, Double temperature, Integer weight, Integer isDefault, Integer status) {}

    public record PromptReq(@NotBlank String templateKey, @NotBlank String version, @NotBlank String title,
                            @NotBlank String content, Integer isActive) {}

    @GetMapping("/models")
    public R<List<Map<String, Object>>> list() {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, config_name, provider, base_url, api_key_ref, model_name, purpose,
                       timeout_seconds, temperature, weight, is_default, status, updated_at
                FROM ai_model_config ORDER BY purpose ASC, is_default DESC, weight DESC, id ASC
                """);
        return R.ok(rows.stream().map(r -> {
            String keyRef = Objects.toString(r.get("api_key_ref"), "");
            boolean keyPresent = !keyRef.isBlank() && System.getenv(keyRef) != null && !System.getenv(keyRef).isBlank();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("configName", r.get("config_name"));
            m.put("provider", r.get("provider"));
            m.put("baseUrl", r.get("base_url"));
            m.put("apiKeyRef", keyRef);
            m.put("apiKeyConfigured", keyPresent || "mock".equalsIgnoreCase(String.valueOf(r.get("provider"))) || "ollama".equalsIgnoreCase(String.valueOf(r.get("provider"))));
            m.put("modelName", r.get("model_name"));
            m.put("purpose", r.get("purpose"));
            m.put("timeoutSeconds", r.get("timeout_seconds"));
            m.put("temperature", r.get("temperature"));
            m.put("weight", r.get("weight"));
            m.put("isDefault", ((Number) r.get("is_default")).intValue() == 1);
            m.put("status", ((Number) r.get("status")).intValue() == 1);
            m.put("updatedAt", String.valueOf(r.get("updated_at")));
            return m;
        }).toList());
    }

    @PostMapping("/models")
    @Transactional
    @OperLog(module = "模型配置", action = "新增模型配置")
    public R<Map<String, String>> create(@Valid @RequestBody ModelReq req) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        if (req.apiKeyRef() != null && (req.apiKeyRef().startsWith("sk-") || req.apiKeyRef().length() > 64)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "禁止明文存储 API Key，请填写环境变量名（如 OPENAI_API_KEY）");
        }
        long id = SnowflakeId.nextId();
        int isDefault = req.isDefault() == null ? 0 : req.isDefault();
        if (isDefault == 1) {
            jdbcTemplate.update("UPDATE ai_model_config SET is_default = 0 WHERE purpose = ?", req.purpose().toUpperCase(Locale.ROOT));
        }
        jdbcTemplate.update("""
                INSERT INTO ai_model_config
                (id, config_name, provider, base_url, api_key_ref, model_name, purpose, timeout_seconds, temperature, weight, is_default, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, req.configName().trim(), req.provider().trim(), req.baseUrl().trim(),
                req.apiKeyRef() == null ? "" : req.apiKeyRef().trim(), req.modelName().trim(),
                req.purpose().toUpperCase(Locale.ROOT),
                req.timeoutSeconds() == null ? 60 : req.timeoutSeconds(),
                req.temperature() == null ? 0.3 : req.temperature(),
                req.weight() == null ? 100 : req.weight(),
                isDefault, req.status() == null ? 1 : req.status());
        return R.ok(Map.of("id", String.valueOf(id)));
    }

    @PutMapping("/models/{id}")
    @Transactional
    @OperLog(module = "模型配置", action = "修改模型配置")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody ModelReq req) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        if (req.apiKeyRef() != null && req.apiKeyRef().startsWith("sk-")) {
            throw new BizException(ErrorCode.BAD_REQUEST, "禁止明文存储 API Key，请填写环境变量名");
        }
        int isDefault = req.isDefault() == null ? 0 : req.isDefault();
        if (isDefault == 1) {
            jdbcTemplate.update("UPDATE ai_model_config SET is_default = 0 WHERE purpose = ?", req.purpose().toUpperCase(Locale.ROOT));
        }
        jdbcTemplate.update("""
                UPDATE ai_model_config SET config_name=?, provider=?, base_url=?, api_key_ref=?, model_name=?, purpose=?,
                timeout_seconds=?, temperature=?, weight=?, is_default=?, status=? WHERE id=?
                """, req.configName().trim(), req.provider().trim(), req.baseUrl().trim(),
                req.apiKeyRef() == null ? "" : req.apiKeyRef().trim(), req.modelName().trim(),
                req.purpose().toUpperCase(Locale.ROOT),
                req.timeoutSeconds() == null ? 60 : req.timeoutSeconds(),
                req.temperature() == null ? 0.3 : req.temperature(),
                req.weight() == null ? 100 : req.weight(),
                isDefault, req.status() == null ? 1 : req.status(), id);
        return R.ok();
    }

    @PutMapping("/models/{id}/default")
    @Transactional
    @OperLog(module = "模型配置", action = "切换默认路由模型")
    public R<Void> setDefault(@PathVariable Long id) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        String purpose = jdbcTemplate.queryForObject("SELECT purpose FROM ai_model_config WHERE id = ?", String.class, id);
        if (purpose == null) throw new BizException(ErrorCode.NOT_FOUND);
        jdbcTemplate.update("UPDATE ai_model_config SET is_default = 0 WHERE purpose = ?", purpose);
        jdbcTemplate.update("UPDATE ai_model_config SET is_default = 1, status = 1 WHERE id = ?", id);
        return R.ok();
    }

    @DeleteMapping("/models/{id}")
    @OperLog(module = "模型配置", action = "删除模型配置")
    public R<Void> delete(@PathVariable Long id) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        jdbcTemplate.update("DELETE FROM ai_model_config WHERE id = ?", id);
        return R.ok();
    }

    @GetMapping("/tools")
    public R<List<ToolConstants.ToolMeta>> tools() {
        UserContext.require();
        return R.ok(ToolConstants.ALL_TOOLS);
    }

    @GetMapping("/prompts")
    public R<List<Map<String, Object>>> prompts() {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, template_key, version, title, content, is_active, updated_at FROM ai_prompt_template ORDER BY template_key, version DESC");
        return R.ok(rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("templateKey", r.get("template_key"));
            m.put("version", r.get("version"));
            m.put("title", r.get("title"));
            m.put("content", r.get("content"));
            m.put("isActive", ((Number) r.get("is_active")).intValue() == 1);
            m.put("updatedAt", String.valueOf(r.get("updated_at")));
            return m;
        }).toList());
    }

    @PostMapping("/prompts")
    @OperLog(module = "Prompt模板", action = "新增模板版本")
    public R<Map<String, String>> createPrompt(@Valid @RequestBody PromptReq req) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        long id = SnowflakeId.nextId();
        if (req.isActive() != null && req.isActive() == 1) {
            jdbcTemplate.update("UPDATE ai_prompt_template SET is_active = 0 WHERE template_key = ?", req.templateKey().trim());
        }
        jdbcTemplate.update(
                "INSERT INTO ai_prompt_template (id, template_key, version, title, content, is_active) VALUES (?, ?, ?, ?, ?, ?)",
                id, req.templateKey().trim(), req.version().trim(), req.title().trim(), req.content(),
                req.isActive() == null ? 1 : req.isActive());
        return R.ok(Map.of("id", String.valueOf(id)));
    }
}
