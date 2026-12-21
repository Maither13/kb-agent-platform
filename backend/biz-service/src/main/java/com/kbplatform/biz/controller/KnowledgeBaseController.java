package com.kbplatform.biz.controller;

import com.kbplatform.biz.service.DocumentIngestService;
import com.kbplatform.common.api.ErrorCode;
import com.kbplatform.common.api.PageResult;
import com.kbplatform.common.api.R;
import com.kbplatform.common.exception.BizException;
import com.kbplatform.common.security.UserContext;
import com.kbplatform.common.security.UserPrincipal;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.common.util.TraceIdHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

@RestController
@RequestMapping("/api/biz/kb")
public class KnowledgeBaseController {
    private static final Set<String> ALLOWED_EXT = Set.of("pdf", "docx", "md", "txt");

    private final JdbcTemplate jdbcTemplate;
    private final DocumentIngestService ingestService;
    private final Path uploadDir;

    public KnowledgeBaseController(
            JdbcTemplate jdbcTemplate,
            DocumentIngestService ingestService,
            @Value("${app.upload-dir:./data/uploads}") String uploadDir) {
        this.jdbcTemplate = jdbcTemplate;
        this.ingestService = ingestService;
        this.uploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public record KbReq(@NotBlank String kbCode, @NotBlank String kbName, String description,
                        Integer chunkSize, Integer chunkOverlap, Integer status) {}

    @GetMapping
    public R<List<Map<String, Object>>> list() {
        UserPrincipal p = UserContext.require();
        List<Map<String, Object>> rows;
        if (p.isAdmin()) {
            rows = jdbcTemplate.queryForList(
                    "SELECT id, kb_code, kb_name, description, chunk_size, chunk_overlap, owner_id, doc_count, status, created_at FROM kb_base ORDER BY id ASC");
        } else if (p.roleIds().isEmpty()) {
            rows = List.of();
        } else {
            String ph = String.join(",", Collections.nCopies(p.roleIds().size(), "?"));
            rows = jdbcTemplate.queryForList("""
                    SELECT DISTINCT b.id, b.kb_code, b.kb_name, b.description, b.chunk_size, b.chunk_overlap,
                                    b.owner_id, b.doc_count, b.status, b.created_at
                    FROM kb_base b
                    JOIN sys_role_ai_perm p ON p.resource_type = 'KB' AND p.resource_key = CAST(b.id AS CHAR)
                    WHERE b.status = 1 AND p.role_id IN (%s)
                    ORDER BY b.id ASC
                    """.formatted(ph), p.roleIds().toArray());
        }
        return R.ok(rows.stream().map(this::mapKb).toList());
    }

    @GetMapping("/all")
    public R<List<Map<String, Object>>> listAll() {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, kb_code, kb_name, description, chunk_size, chunk_overlap, owner_id, doc_count, status, created_at FROM kb_base ORDER BY id ASC");
        return R.ok(rows.stream().map(this::mapKb).toList());
    }

    @PostMapping
    public R<Map<String, String>> create(@Valid @RequestBody KbReq req) {
        UserPrincipal p = UserContext.require();
        if (!p.isSupervisorOrAdmin()) throw new BizException(ErrorCode.FORBIDDEN, "无权创建知识库");
        long id = SnowflakeId.nextId();
        jdbcTemplate.update("""
                INSERT INTO kb_base (id, kb_code, kb_name, description, chunk_size, chunk_overlap, owner_id, doc_count, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)
                """, id, req.kbCode().trim(), req.kbName().trim(), req.description(),
                req.chunkSize() == null ? 600 : req.chunkSize(),
                req.chunkOverlap() == null ? 100 : req.chunkOverlap(),
                p.userId(), req.status() == null ? 1 : req.status());
        return R.ok(Map.of("id", String.valueOf(id)));
    }

    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody KbReq req) {
        if (!UserContext.require().isSupervisorOrAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        jdbcTemplate.update("""
                UPDATE kb_base SET kb_code=?, kb_name=?, description=?, chunk_size=?, chunk_overlap=?, status=? WHERE id=?
                """, req.kbCode().trim(), req.kbName().trim(), req.description(),
                req.chunkSize() == null ? 600 : req.chunkSize(),
                req.chunkOverlap() == null ? 100 : req.chunkOverlap(),
                req.status() == null ? 1 : req.status(), id);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Transactional
    public R<Void> delete(@PathVariable Long id) {
        if (!UserContext.require().isAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        jdbcTemplate.update("DELETE FROM kb_chunk WHERE kb_id = ?", id);
        jdbcTemplate.update("DELETE FROM kb_document WHERE kb_id = ?", id);
        jdbcTemplate.update("DELETE FROM kb_base WHERE id = ?", id);
        return R.ok();
    }

    @GetMapping("/{kbId}/documents")
    public R<PageResult<Map<String, Object>>> documents(
            @PathVariable Long kbId,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        UserContext.require();
        int offset = Math.max(0, (pageNum - 1) * pageSize);
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM kb_document WHERE kb_id = ?", Long.class, kbId);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, kb_id, doc_name, file_type, file_size, parse_status, chunk_count, error_msg, uploaded_by, created_at, updated_at
                FROM kb_document WHERE kb_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """, kbId, pageSize, offset);
        List<Map<String, Object>> records = rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("kbId", String.valueOf(r.get("kb_id")));
            m.put("docName", r.get("doc_name"));
            m.put("fileType", r.get("file_type"));
            m.put("fileSize", r.get("file_size"));
            m.put("parseStatus", r.get("parse_status"));
            m.put("chunkCount", r.get("chunk_count"));
            m.put("errorMsg", Objects.toString(r.get("error_msg"), ""));
            m.put("uploadedBy", String.valueOf(r.get("uploaded_by")));
            m.put("createdAt", String.valueOf(r.get("created_at")));
            return m;
        }).toList();
        return R.ok(PageResult.of(total == null ? 0 : total, pageNum, pageSize, records));
    }

    @PostMapping("/{kbId}/documents")
    public R<Map<String, Object>> uploadDocument(@PathVariable Long kbId, @RequestParam("file") MultipartFile file) throws IOException {
        UserPrincipal p = UserContext.require();
        if (!p.isSupervisorOrAdmin()) throw new BizException(ErrorCode.FORBIDDEN, "仅管理员或客服主管可上传文档");
        if (file == null || file.isEmpty()) throw new BizException(ErrorCode.BAD_REQUEST, "上传文件不能为空");

        Map<String, Object> kb = jdbcTemplate.queryForMap(
                "SELECT id, chunk_size, chunk_overlap FROM kb_base WHERE id = ?", kbId);
        int chunkSize = ((Number) kb.get("chunk_size")).intValue();
        int chunkOverlap = ((Number) kb.get("chunk_overlap")).intValue();

        String originalName = Optional.ofNullable(file.getOriginalFilename()).orElse("document.txt");
        String safeName = Paths.get(originalName).getFileName().toString().replaceAll("[^\\w.\\-\\u4e00-\\u9fff]", "_");
        int dot = safeName.lastIndexOf('.');
        String ext = dot >= 0 ? safeName.substring(dot + 1).toLowerCase(Locale.ROOT) : "txt";
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅支持上传 PDF / DOCX / Markdown / TXT 文件");
        }

        long docId = SnowflakeId.nextId();
        Path kbDir = uploadDir.resolve(String.valueOf(kbId));
        Files.createDirectories(kbDir);
        Path target = kbDir.resolve(docId + "_" + safeName);
        file.transferTo(target);

        jdbcTemplate.update("""
                INSERT INTO kb_document (id, kb_id, doc_name, file_type, file_size, storage_path, parse_status, chunk_count, uploaded_by)
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING', 0, ?)
                """, docId, kbId, safeName, ext, file.getSize(), target.toString(), p.userId());
        ingestService.refreshDocCount(kbId);
        ingestService.processAsync(kbId, docId, safeName, ext, target, chunkSize, chunkOverlap, TraceIdHolder.getOrCreate());

        return R.ok(Map.of(
                "docId", String.valueOf(docId),
                "docName", safeName,
                "parseStatus", "PENDING"
        ));
    }

    @PostMapping("/documents/{docId}/reparse")
    public R<Void> reparse(@PathVariable Long docId) {
        if (!UserContext.require().isSupervisorOrAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        Map<String, Object> doc = jdbcTemplate.queryForMap(
                "SELECT d.id, d.kb_id, d.doc_name, d.file_type, d.storage_path, b.chunk_size, b.chunk_overlap FROM kb_document d JOIN kb_base b ON b.id = d.kb_id WHERE d.id = ?",
                docId);
        Path path = Paths.get(String.valueOf(doc.get("storage_path")));
        if (!Files.exists(path)) {
            throw new BizException(ErrorCode.NOT_FOUND, "源文档文件不存在，无法重新切片");
        }
        ingestService.processAsync(
                ((Number) doc.get("kb_id")).longValue(), docId,
                String.valueOf(doc.get("doc_name")), String.valueOf(doc.get("file_type")),
                path, ((Number) doc.get("chunk_size")).intValue(), ((Number) doc.get("chunk_overlap")).intValue(),
                TraceIdHolder.getOrCreate());
        return R.ok();
    }

    @GetMapping("/documents/{docId}/chunks")
    public R<List<Map<String, Object>>> chunks(@PathVariable Long docId) {
        UserContext.require();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, kb_id, doc_id, doc_name, chunk_index, page_no, heading, content, token_count, created_at
                FROM kb_chunk WHERE doc_id = ? ORDER BY chunk_index ASC
                """, docId);
        return R.ok(rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.get("id")));
            m.put("kbId", String.valueOf(r.get("kb_id")));
            m.put("docId", String.valueOf(r.get("doc_id")));
            m.put("docName", r.get("doc_name"));
            m.put("chunkIndex", r.get("chunk_index"));
            m.put("pageNo", r.get("page_no"));
            m.put("heading", Objects.toString(r.get("heading"), ""));
            m.put("content", r.get("content"));
            m.put("tokenCount", r.get("token_count"));
            return m;
        }).toList());
    }

    @DeleteMapping("/documents/{docId}")
    @Transactional
    public R<Void> deleteDocument(@PathVariable Long docId) {
        if (!UserContext.require().isSupervisorOrAdmin()) throw new BizException(ErrorCode.FORBIDDEN);
        List<Long> kbIds = jdbcTemplate.queryForList("SELECT kb_id FROM kb_document WHERE id = ?", Long.class, docId);
        jdbcTemplate.update("DELETE FROM kb_chunk WHERE doc_id = ?", docId);
        jdbcTemplate.update("DELETE FROM kb_document WHERE id = ?", docId);
        if (!kbIds.isEmpty()) ingestService.refreshDocCount(kbIds.get(0));
        return R.ok();
    }

    private Map<String, Object> mapKb(Map<String, Object> r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(r.get("id")));
        m.put("kbCode", r.get("kb_code"));
        m.put("kbName", r.get("kb_name"));
        m.put("description", Objects.toString(r.get("description"), ""));
        m.put("chunkSize", r.get("chunk_size"));
        m.put("chunkOverlap", r.get("chunk_overlap"));
        m.put("ownerId", String.valueOf(r.get("owner_id")));
        m.put("docCount", r.get("doc_count"));
        m.put("status", r.get("status"));
        m.put("createdAt", String.valueOf(r.get("created_at")));
        return m;
    }
}
