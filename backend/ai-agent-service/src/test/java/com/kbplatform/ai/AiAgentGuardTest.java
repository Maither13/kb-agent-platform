package com.kbplatform.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbplatform.ai.service.AgentToolExecutor;
import com.kbplatform.ai.service.RagService;
import com.kbplatform.common.constant.ToolConstants;
import com.kbplatform.common.dto.SharedDtos.AiPermSummaryDTO;
import com.kbplatform.common.security.UserPrincipal;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AiAgentGuardTest {

    @Test
    void unauthorizedToolCallIsDenied() {
        AgentToolExecutor executor = new AgentToolExecutor(
                null, new ObjectMapper(), "http://127.0.0.1:8082", "tok", 10);
        UserPrincipal employee = new UserPrincipal(3L, "alice", "员工", List.of(3L), List.of("EMPLOYEE"));
        AiPermSummaryDTO perms = new AiPermSummaryDTO(List.of(1L), List.of(ToolConstants.SEARCH_KNOWLEDGE_BASE));

        AgentToolExecutor.ToolExecResult result = executor.execute(
                "c1", ToolConstants.ASSIGN_TICKET, Map.of("ticketNo", "TK20261220001", "assigneeId", 2L),
                employee, perms, 100L, "trace-test-1");
        assertEquals("DENIED", result.record().status());
        assertTrue(result.record().resultSummary().contains("assign_ticket"));
    }

    @Test
    void unauthorizedKnowledgeBaseIsDenied() {
        RagService rag = new RagService(null, null, new ObjectMapper(), 5, 0.65, 0.28, "embedded", "", "", "");
        var res = rag.search("报销流程", List.of(1L), 99L, 5);
        assertTrue(res.denied());
        assertTrue(res.citations().isEmpty());
    }
}
