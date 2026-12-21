package com.kbplatform.ai.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.common.util.VectorMath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Computes deterministic normalized local vectors for seeded kb_chunk rows that have NULL embeddings.
 */
@Component
public class SeedEmbeddingBootstrap {
    private static final Logger log = LoggerFactory.getLogger(SeedEmbeddingBootstrap.class);
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public SeedEmbeddingBootstrap(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void populateMissingEmbeddings() {
        try {
            List<Map<String, Object>> missing = jdbcTemplate.queryForList(
                    "SELECT id, heading, content FROM kb_chunk WHERE embedding_json IS NULL OR embedding_json = ''");
            for (Map<String, Object> r : missing) {
                String text = Objects.toString(r.get("heading"), "") + " " + Objects.toString(r.get("content"), "");
                String json = objectMapper.writeValueAsString(VectorMath.embedLocal(text));
                jdbcTemplate.update("UPDATE kb_chunk SET embedding_json = ? WHERE id = ?", json, r.get("id"));
            }
            if (!missing.isEmpty()) {
                log.info("Populated local embeddings for {} seeded chunks", missing.size());
            }
        } catch (Exception ex) {
            log.debug("Skipped seed embedding bootstrap: {}", ex.getMessage());
        }
    }
}
