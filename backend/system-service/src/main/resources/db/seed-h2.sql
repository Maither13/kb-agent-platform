-- H2 (MODE=MySQL) idempotent seed data for zero-middleware local development
MERGE INTO sys_dept (id, parent_id, dept_name, sort_order, status) KEY(id) VALUES
(100, 0, '总公司', 0, 1),
(101, 100, '技术与平台部', 1, 1),
(102, 100, '客户支持中心', 2, 1),
(103, 100, '综合业务部', 3, 1);

MERGE INTO sys_user (id, username, password_hash, nickname, email, phone, dept_id, status) KEY(id) VALUES
(1, 'admin', '$2a$10$qCGbyx/qlUGnNCoMwJE7jeRn8izok5sPJO7FIlL3ru8B4EVRsXGWa', '系统管理员', 'admin@kbplatform.local', '13800000001', 101, 1),
(2, 'support', '$2a$10$ZL0vmXoeBoL0QqUu.Aznq.ipHM04w2KKCaWVAEaJrCzQuzk5cBuJW', '李主管', 'support@kbplatform.local', '13800000002', 102, 1),
(3, 'employee', '$2a$10$bygYoPKXuXT5L.pMhvRvj.eqb0jRZKeHZkVR6skLjkDckFc2mkPBC', '张员工', 'employee@kbplatform.local', '13800000003', 103, 1);

MERGE INTO sys_role (id, role_code, role_name, description, status) KEY(id) VALUES
(1, 'ADMIN', '超级管理员', '拥有全量后台菜单、全库检索与所有 Agent 工具权限', 1),
(2, 'SUPPORT_LEAD', '客服主管', '负责工单指派与知识库维护，可访问全库与所有工具', 1),
(3, 'EMPLOYEE', '普通员工', '可访问公开制度库与基础提问/建单/查单工具，不可指派工单或查看机密运维库', 1);

MERGE INTO sys_user_role (id, user_id, role_id) KEY(id) VALUES
(1, 1, 1),
(2, 2, 2),
(3, 3, 3);

MERGE INTO sys_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort_order, visible, status) KEY(id) VALUES
(1, 0, '数据看板', 'MENU', '/dashboard', 'Dashboard', 'stats:view', 'DataAnalysis', 1, 1, 1),
(2, 0, 'AI 联调工作台', 'MENU', '/chat', 'ChatPlayground', 'ai:chat', 'ChatDotRound', 2, 1, 1),
(3, 0, '知识库管理', 'MENU', '/kb', 'KnowledgeBase', 'kb:view', 'FolderOpened', 3, 1, 1),
(4, 0, '工单协作中心', 'MENU', '/tickets', 'Tickets', 'ticket:view', 'Tickets', 4, 1, 1),
(5, 0, '系统与审计', 'DIR', '/system', '', '', 'Setting', 5, 1, 1),
(51, 5, '用户管理', 'MENU', '/system/users', 'SystemUsers', 'sys:user:view', 'User', 1, 1, 1),
(52, 5, '角色与AI权限', 'MENU', '/system/roles', 'SystemRoles', 'sys:role:view', 'Avatar', 2, 1, 1),
(53, 5, '菜单权限树', 'MENU', '/system/menus', 'SystemMenus', 'sys:menu:view', 'Menu', 3, 1, 1),
(54, 5, '数据字典', 'MENU', '/system/dicts', 'SystemDicts', 'sys:dict:view', 'Collection', 4, 1, 1),
(55, 5, '模型与Prompt', 'MENU', '/system/models', 'SystemModels', 'sys:model:view', 'Cpu', 5, 1, 1),
(56, 5, '审计与调用链', 'MENU', '/system/logs', 'AuditLogs', 'sys:log:view', 'Document', 6, 1, 1),
(301, 3, '新建知识库', 'BUTTON', '', '', 'kb:create', '', 1, 0, 1),
(302, 3, '上传文档', 'BUTTON', '', '', 'kb:upload', '', 2, 0, 1),
(303, 3, '删除文档', 'BUTTON', '', '', 'kb:delete', '', 3, 0, 1),
(401, 4, '指派工单', 'BUTTON', '', '', 'ticket:assign', '', 1, 0, 1),
(511, 51, '编辑用户', 'BUTTON', '', '', 'sys:user:edit', '', 1, 0, 1),
(521, 52, '编辑角色权限', 'BUTTON', '', '', 'sys:role:edit', '', 1, 0, 1),
(541, 54, '编辑字典', 'BUTTON', '', '', 'sys:dict:edit', '', 1, 0, 1),
(551, 55, '编辑模型配置', 'BUTTON', '', '', 'sys:model:edit', '', 1, 0, 1);

MERGE INTO sys_role_menu (id, role_id, menu_id) KEY(id) VALUES
(201, 2, 1), (202, 2, 2), (203, 2, 3), (204, 2, 4), (205, 2, 301), (206, 2, 302), (207, 2, 401),
(301, 3, 1), (302, 3, 2), (303, 3, 4);

MERGE INTO sys_role_ai_perm (id, role_id, resource_type, resource_key) KEY(id) VALUES
(1, 2, 'KB', '1'),
(2, 2, 'KB', '2'),
(3, 2, 'TOOL', 'search_knowledge_base'),
(4, 2, 'TOOL', 'create_ticket'),
(5, 2, 'TOOL', 'query_ticket_status'),
(6, 2, 'TOOL', 'list_my_tickets'),
(7, 2, 'TOOL', 'assign_ticket'),
(8, 3, 'KB', '1'),
(9, 3, 'TOOL', 'search_knowledge_base'),
(10, 3, 'TOOL', 'create_ticket'),
(11, 3, 'TOOL', 'query_ticket_status'),
(12, 3, 'TOOL', 'list_my_tickets');

MERGE INTO sys_dict_type (id, dict_name, dict_type, remark, status) KEY(id) VALUES
(1, '工单分类', 'ticket_category', '业务工单类型枚举', 1),
(2, '工单优先级', 'ticket_priority', '工单响应等级', 1),
(3, '工单状态', 'ticket_status', '工单流转状态机', 1);

MERGE INTO sys_dict_data (id, dict_type, dict_label, dict_value, sort_order, tag_type, status) KEY(id) VALUES
(1, 'ticket_category', 'IT 技术支持', 'IT_SUPPORT', 1, 'primary', 1),
(2, 'ticket_category', '权限与账号', 'IT_ACCESS', 2, 'warning', 1),
(3, 'ticket_category', '财务报销', 'FINANCE', 3, 'success', 1),
(4, 'ticket_category', '人事行政', 'HR', 4, 'info', 1),
(5, 'ticket_priority', '高', 'HIGH', 1, 'danger', 1),
(6, 'ticket_priority', '中', 'MEDIUM', 2, 'warning', 1),
(7, 'ticket_priority', '低', 'LOW', 3, 'info', 1),
(8, 'ticket_status', '待处理', 'OPEN', 1, 'primary', 1),
(9, 'ticket_status', '处理中', 'IN_PROGRESS', 2, 'warning', 1),
(10, 'ticket_status', '已解决', 'RESOLVED', 3, 'success', 1),
(11, 'ticket_status', '已关闭', 'CLOSED', 4, 'info', 1);

MERGE INTO ai_model_config (id, config_name, provider, base_url, api_key_ref, model_name, purpose, timeout_seconds, temperature, weight, is_default, status) KEY(id) VALUES
(1, '默认-Mock 零依赖演示模型', 'mock', 'mock://local', '', 'kb-agent-mock-v1', 'CHAT', 30, 0.3, 100, 1, 1),
(2, '主模型-OpenAI 兼容远程', 'openai_compat', 'https://api.openai.com/v1', 'OPENAI_API_KEY', 'gpt-4o-mini', 'CHAT', 60, 0.3, 90, 0, 1),
(3, '主模型-通义千问 DashScope', 'dashscope', 'https://dashscope.aliyuncs.com/compatible-mode/v1', 'DASHSCOPE_API_KEY', 'qwen-plus', 'CHAT', 60, 0.3, 85, 0, 1),
(4, '兜底-本地 Ollama Qwen2.5', 'ollama', 'http://127.0.0.1:11434', '', 'qwen2.5:7b', 'CHAT', 90, 0.3, 70, 0, 1),
(5, '向量模型-OpenAI Embedding', 'openai_compat', 'https://api.openai.com/v1', 'OPENAI_API_KEY', 'text-embedding-3-small', 'EMBEDDING', 30, 0.0, 90, 0, 1),
(6, '向量模型-本地 Ollama nomic', 'ollama', 'http://127.0.0.1:11434', '', 'nomic-embed-text', 'EMBEDDING', 30, 0.0, 80, 0, 1);

MERGE INTO ai_prompt_template (id, template_key, version, title, content, is_active) KEY(id) VALUES
(1, 'rag_assistant', 'v1.0', '企业知识库 RAG 问答助手',
 '你是企业智能知识库与工单助手。严格基于检索到的知识切片和工具执行结果作答，正文中用 [1]、[2] 标注引用来源；若无命中且无需调用工具，请礼貌说明未检索到依据并引导用户转人工工单，严禁编造事实。', 1);

MERGE INTO kb_base (id, kb_code, kb_name, description, chunk_size, chunk_overlap, owner_id, doc_count, status) KEY(id) VALUES
(1, 'hr_admin', '员工制度与行政指南', '涵盖差旅报销、请假年假、VPN 办公与常用 IT FAQ（全员可见）', 600, 100, 1, 2, 1),
(2, 'it_ops', '内部 IT 运维规范', '服务器发布、生产变更审批与值班 SLA 规范（仅管理员/主管可见）', 600, 100, 1, 1, 1);

MERGE INTO kb_document (id, kb_id, doc_name, file_type, file_size, storage_path, parse_status, chunk_count, uploaded_by) KEY(id) VALUES
(11, 1, '员工差旅与费用报销制度_2026.md', 'md', 1820, 'seed://hr_policy_expense.md', 'READY', 2, 1),
(12, 1, '远程办公与VPN使用FAQ.md', 'md', 1560, 'seed://hr_vpn_faq.md', 'READY', 2, 1),
(21, 2, '生产环境发布与变更审批规范.md', 'md', 1420, 'seed://it_release_sop.md', 'READY', 2, 1);

MERGE INTO kb_chunk (id, kb_id, doc_id, doc_name, chunk_index, page_no, heading, content, embedding_json, token_count) KEY(id) VALUES
(1101, 1, 11, '员工差旅与费用报销制度_2026.md', 0, 1, '差旅报销提交时限与材料',
 '员工出差结束后需在 7 个工作日内登录财务系统发起报销申请。必备材料包括：电子增值税发票、交通行程单（机票/高铁）、酒店水单及部门主管审批通过的出差单。逾期超过 30 天需附情况说明并经财务总监特批。', NULL, 86),
(1102, 1, 11, '员工差旅与费用报销制度_2026.md', 1, 2, '住宿与餐补标准',
 '一线城市（北上广深）住宿标准上限为 500 元/晚，新一线城市 380 元/晚，其他城市 300 元/晚。出差伙食补贴按 100 元/天包干发放，随差旅单统一打款至员工工资卡。', NULL, 74),
(1201, 1, 12, '远程办公与VPN使用FAQ.md', 0, 1, 'VPN 申请与开通流程',
 '员工远程办公前需提交「权限与账号」类型工单申请开通企业 VPN。申请中请注明部门、预计使用周期及需访问的测试/内网环境。IT 团队将在 1 个工作日内完成审批并邮件下发 WireGuard 配置文件与初始动态口令。', NULL, 88),
(1202, 1, 12, '远程办公与VPN使用FAQ.md', 1, 1, 'VPN 常见故障排查',
 '若出现 VPN 连接超时，请先确认本地网络可正常访问外网、系统时间误差不超过 30 秒且已开启双因素令牌。仍无法连接时可直接创建 IT_SUPPORT 工单并附上报错截图。', NULL, 72),
(2101, 2, 21, '生产环境发布与变更审批规范.md', 0, 1, '变更窗口与审批分级',
 '生产环境常规发布窗口为每周二、周四晚 20:00 至 22:00。涉及数据库表结构变更、核心网关路由或鉴权规则调整的发布属于高风险变更，必须提前 24 小时提交变更单并由技术负责人与运维值班双人审批。', NULL, 92),
(2102, 2, 21, '生产环境发布与变更审批规范.md', 1, 2, '故障响应 SLA 与回滚机制',
 'P1 级生产故障需 5 分钟内响应、30 分钟内止血或回滚。每次发布必须保留上一个可运行镜像标签，回滚操作完成后 24 小时内需组织复盘并沉淀至内部知识库。', NULL, 75);

MERGE INTO biz_ticket (id, ticket_no, title, description, category, priority, status, creator_id, creator_name, assignee_id, assignee_name, source_session_id, source_type, resolved_at, created_at) KEY(id) VALUES
(1001, 'TK20261220001', '申请开通远程办公 VPN 权限', '因下周驻场支持项目，申请开通企业 VPN 访问研发测试环境。', 'IT_ACCESS', 'HIGH', 'IN_PROGRESS', 3, '张员工', 2, '李主管', 5001, 'AGENT', NULL, DATEADD('DAY', -2, CURRENT_TIMESTAMP)),
(1002, 'TK20261220002', '三楼东区打印机频繁卡纸维修', 'A3 进纸盒连续卡纸 3 次，需要行政/IT 人员协助检查滚轮。', 'IT_SUPPORT', 'MEDIUM', 'OPEN', 3, '张员工', NULL, NULL, NULL, 'MANUAL', NULL, DATEADD('DAY', -1, CURRENT_TIMESTAMP)),
(1003, 'TK20261218001', '差旅电子发票报销金额核对异常', '上传高铁电子客票后系统识别税额偏低，请财务协助核验。', 'FINANCE', 'LOW', 'RESOLVED', 3, '张员工', 2, '李主管', 5002, 'AGENT', DATEADD('DAY', -1, CURRENT_TIMESTAMP), DATEADD('DAY', -3, CURRENT_TIMESTAMP)),
(1004, 'TK20261219001', '补充 Q4 生产发布回滚手册文档', '请将最新灰度回滚脚本整理到内部 IT 运维知识库。', 'IT_SUPPORT', 'MEDIUM', 'CLOSED', 2, '李主管', 1, '系统管理员', NULL, 'MANUAL', DATEADD('HOUR', -12, CURRENT_TIMESTAMP), DATEADD('DAY', -2, CURRENT_TIMESTAMP));

MERGE INTO biz_ticket_log (id, ticket_id, ticket_no, action, from_status, to_status, operator_id, operator_name, remark) KEY(id) VALUES
(1, 1001, 'TK20261220001', 'CREATE', NULL, 'OPEN', 3, '张员工', '由 AI Agent 自动创建工单'),
(2, 1001, 'TK20261220001', 'ASSIGN', 'OPEN', 'IN_PROGRESS', 2, '李主管', '指派给 李主管（VPN 开通跟进）'),
(3, 1002, 'TK20261220002', 'CREATE', NULL, 'OPEN', 3, '张员工', '用户手动创建工单'),
(4, 1003, 'TK20261218001', 'CREATE', NULL, 'OPEN', 3, '张员工', '由 AI Agent 自动创建工单'),
(5, 1003, 'TK20261218001', 'STATUS_CHANGE', 'OPEN', 'RESOLVED', 2, '李主管', '已核对并重新推送报销单');

MERGE INTO ai_session (id, user_id, title, kb_id, message_count, last_message_at) KEY(id) VALUES
(5001, 3, 'VPN 开通与报销咨询', 1, 2, DATEADD('DAY', -1, CURRENT_TIMESTAMP)),
(5002, 1, '生产发布窗口规范查询', 2, 2, CURRENT_TIMESTAMP);

MERGE INTO ai_message (id, session_id, user_id, role, content, citations_json, tool_calls_json, model_name, trace_id, prompt_tokens, completion_tokens) KEY(id) VALUES
(6001, 5001, 3, 'user', 'VPN 远程办公怎么申请？', '[]', '[]', NULL, 'seedtrace0000001', 0, 0),
(6002, 5001, 3, 'assistant', '员工远程办公前需提交「权限与账号」类型工单申请开通企业 VPN，IT 团队将在 1 个工作日内完成审批 [1]。', '[{"index":1,"chunkId":"1201","kbId":"1","docId":"12","docName":"远程办公与VPN使用FAQ.md","pageNo":1,"heading":"VPN 申请与开通流程","snippet":"员工远程办公前需提交权限与账号类型工单...","score":0.82}]', '[{"callId":"c1","toolName":"search_knowledge_base","status":"SUCCESS","resultSummary":"命中 1 条切片","durationMs":24}]', 'kb-agent-mock-v1', 'seedtrace0000001', 142, 68),
(6003, 5002, 1, 'user', '生产环境常规发布窗口是什么时候？', '[]', '[]', NULL, 'seedtrace0000002', 0, 0),
(6004, 5002, 1, 'assistant', '生产环境常规发布窗口为每周二、周四晚 20:00 至 22:00 [1]。', '[{"index":1,"chunkId":"2101","kbId":"2","docId":"21","docName":"生产环境发布与变更审批规范.md","pageNo":1,"heading":"变更窗口与审批分级","snippet":"生产环境常规发布窗口为每周二、周四晚...","score":0.86}]', '[{"callId":"c2","toolName":"search_knowledge_base","status":"SUCCESS","resultSummary":"命中 1 条切片","durationMs":19}]', 'kb-agent-mock-v1', 'seedtrace0000002', 135, 52);

MERGE INTO ai_call_log (id, trace_id, user_id, username, session_id, provider, model_name, question_summary, hit_chunk_ids, hit_chunk_count, is_refused, tool_calls_json, prompt_tokens, completion_tokens, ttft_ms, total_ms, status, error_msg, created_at) KEY(id) VALUES
(7001, 'seedtrace0000001', 3, 'employee', 5001, 'mock', 'kb-agent-mock-v1', 'VPN 远程办公怎么申请？', '1201,1202', 2, 0, '[{"toolName":"search_knowledge_base","status":"SUCCESS","durationMs":24}]', 142, 68, 45, 290, 'SUCCESS', NULL, DATEADD('DAY', -4, CURRENT_TIMESTAMP)),
(7002, 'seedtrace0000002', 1, 'admin', 5002, 'mock', 'kb-agent-mock-v1', '生产环境常规发布窗口是什么时候？', '2101', 1, 0, '[{"toolName":"search_knowledge_base","status":"SUCCESS","durationMs":19}]', 135, 52, 38, 240, 'SUCCESS', NULL, DATEADD('DAY', -3, CURRENT_TIMESTAMP)),
(7003, 'seedtrace0000003', 3, 'employee', 5001, 'openai_compat', 'gpt-4o-mini', '差旅报销几天内提交发票？', '1101', 1, 0, '[{"toolName":"search_knowledge_base","status":"SUCCESS","durationMs":31}]', 260, 120, 420, 1180, 'SUCCESS', NULL, DATEADD('DAY', -2, CURRENT_TIMESTAMP)),
(7004, 'seedtrace0000004', 3, 'employee', 5001, 'mock', 'kb-agent-mock-v1', '帮我提个工单：申请开通 VPN', '', 0, 0, '[{"toolName":"create_ticket","status":"SUCCESS","durationMs":68}]', 158, 84, 52, 310, 'SUCCESS', NULL, DATEADD('DAY', -2, CURRENT_TIMESTAMP)),
(7005, 'seedtrace0000005', 3, 'employee', 5001, 'mock', 'kb-agent-mock-v1', '查询工单 TK20261220001 状态', '', 0, 0, '[{"toolName":"query_ticket_status","status":"SUCCESS","durationMs":41}]', 130, 62, 40, 260, 'SUCCESS', NULL, DATEADD('DAY', -1, CURRENT_TIMESTAMP)),
(7006, 'seedtrace0000006', 3, 'employee', 5001, 'mock', 'kb-agent-mock-v1', '把工单 TK20261220001 指派给管理员', '', 0, 1, '[{"toolName":"assign_ticket","status":"DENIED","durationMs":11}]', 118, 45, 34, 150, 'DENIED', '角色无权调用 assign_ticket', DATEADD('DAY', -1, CURRENT_TIMESTAMP)),
(7007, 'seedtrace0000007', 2, 'support', 5002, 'ollama', 'qwen2.5:7b', '一线城市出差住宿标准是多少？', '1102', 1, 0, '[{"toolName":"search_knowledge_base","status":"SUCCESS","durationMs":28}]', 190, 96, 310, 920, 'SUCCESS', NULL, CURRENT_TIMESTAMP),
(7008, 'seedtrace0000008', 3, 'employee', 5001, 'mock', 'kb-agent-mock-v1', '海外出差签证补贴标准是多少？', '', 0, 1, '[{"toolName":"search_knowledge_base","status":"SUCCESS","durationMs":22}]', 120, 56, 36, 185, 'SUCCESS', NULL, CURRENT_TIMESTAMP);

MERGE INTO ai_feedback (id, message_id, session_id, user_id, rating, comment) KEY(id) VALUES
(8001, 6002, 5001, 3, 1, '步骤很清楚'),
(8002, 6004, 5002, 1, 1, '准确命中规范原文');
