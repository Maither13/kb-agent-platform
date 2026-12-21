package com.kbplatform.common.constant;

import java.util.List;

public final class ToolConstants {
    private ToolConstants() {}

    public static final String SEARCH_KNOWLEDGE_BASE = "search_knowledge_base";
    public static final String CREATE_TICKET = "create_ticket";
    public static final String QUERY_TICKET_STATUS = "query_ticket_status";
    public static final String LIST_MY_TICKETS = "list_my_tickets";
    public static final String ASSIGN_TICKET = "assign_ticket";

    public record ToolMeta(String toolName, String label, String description, String defaultPermission) {}

    public static final List<ToolMeta> ALL_TOOLS = List.of(
            new ToolMeta(SEARCH_KNOWLEDGE_BASE, "检索企业知识库", "按授权范围检索企业知识库并返回带引用切片", "全部登录角色"),
            new ToolMeta(CREATE_TICKET, "创建业务工单", "根据对话内容自动创建业务工单并生成单号", "全部登录角色"),
            new ToolMeta(QUERY_TICKET_STATUS, "查询工单状态", "按工单号查询当前状态、处理人与最新进展", "仅限本人/处理人/管理员"),
            new ToolMeta(LIST_MY_TICKETS, "查看我的工单", "分页列出当前用户的未完成或历史工单", "全部登录角色"),
            new ToolMeta(ASSIGN_TICKET, "指派工单处理人", "将指定工单指派给对应部门处理人", "仅限客服主管/管理员")
    );
}
