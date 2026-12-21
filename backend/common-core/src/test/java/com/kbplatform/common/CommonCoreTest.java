package com.kbplatform.common;

import com.kbplatform.common.security.JwtClaims;
import com.kbplatform.common.security.JwtUtil;
import com.kbplatform.common.util.SnowflakeId;
import com.kbplatform.common.util.TextChunker;
import com.kbplatform.common.util.VectorMath;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommonCoreTest {

    @Test
    void jwtRoundTrip() {
        JwtUtil jwt = new JwtUtil("test-secret-key-with-at-least-32-characters-1234", Duration.ofMinutes(30));
        String token = jwt.createToken(1001L, "admin", "管理员", List.of(1L, 2L), List.of("ADMIN"));
        JwtClaims claims = jwt.parse(token);
        assertEquals(1001L, claims.userId());
        assertEquals("admin", claims.username());
        assertEquals(List.of(1L, 2L), claims.roleIds());
        assertEquals(List.of("ADMIN"), claims.roleCodes());
        assertNotNull(claims.jti());
    }

    @Test
    void snowflakeMonotonicUnique() {
        long a = SnowflakeId.nextId();
        long b = SnowflakeId.nextId();
        assertTrue(b > a);
    }

    @Test
    void chunkerAndVectorMathWork() {
        String md = "# 报销制度\n差旅报销需要在出差结束后7个工作日内提交电子发票和行程单。\n\n# VPN申请\n员工远程办公前需在IT平台提交VPN开通工单。";
        List<TextChunker.ChunkSegment> segments = TextChunker.split(md, 400, 50);
        assertFalse(segments.isEmpty());
        float[] q = VectorMath.embedLocal("出差报销发票");
        float[] d1 = VectorMath.embedLocal("差旅报销需要提交电子发票");
        float[] d2 = VectorMath.embedLocal("打印机卡纸维修流程");
        assertTrue(VectorMath.cosineSimilarity(q, d1) > VectorMath.cosineSimilarity(q, d2));
        assertTrue(VectorMath.lexicalScore("报销发票", "差旅报销需要提交电子发票") > VectorMath.lexicalScore("报销发票", "打印机卡纸"));
    }
}
