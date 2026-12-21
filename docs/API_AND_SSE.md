# API 与 SSE 流式接口契约

所有非流式 REST 接口统一响应格式：

```json
{
  "code": 200,
  "message": "ok",
  "traceId": "c1f8a290b4e14f22",
  "data": {},
  "timestamp": 1766236800000
}
```

网关统一入口：`http://127.0.0.1:8080`（除 `/api/system/auth/login` 与 `/api/system/auth/register` 外，均需请求头 `Authorization: Bearer <token>`）。

## 核心接口清单

| 分类 | 方法与路径 | 说明 |
| --- | --- | --- |
| 认证 | `POST /api/system/auth/login` | 登录签发 JWT |
| 认证 | `GET /api/system/auth/menus` | 获取动态菜单树与按钮权限列表 |
| 用户 | `GET/POST/PUT/DELETE /api/system/users` | 用户管理 CRUD |
| 角色 | `GET/POST/PUT/DELETE /api/system/roles` | 角色管理 |
| AI 权限 | `GET/PUT /api/system/roles/{id}/ai-perms` | 配置角色知识库 ID 与 Agent Tool 白名单 |
| 模型 | `GET/POST/PUT/DELETE /api/system/models` | 模型配置与 `PUT /{id}/default` 切换路由 |
| Prompt | `GET/POST /api/system/prompts` | Prompt 模板版本 |
| 审计 | `GET /api/system/logs/oper` | 操作审计日志 |
| 调用链 | `GET /api/system/logs/ai-calls` | AI 调用链日志（支持 `traceId` 检索） |
| 知识库 | `GET /api/biz/kb`（授权）/ `/all`（全量） | 知识库 CRUD |
| 文档 | `POST /api/biz/kb/{kbId}/documents` | 上传 PDF/DOCX/MD/TXT 触发异步解析切片 |
| 切片 | `GET /api/biz/kb/documents/{docId}/chunks` | 查看文档切片明细 |
| 工单 | `GET/POST /api/biz/tickets` | 工单分页查询与创建 |
| 工单 | `GET /api/biz/tickets/{ticketNo}` | 工单详情与流转记录 |
| 工单 | `PUT /api/biz/tickets/{ticketNo}/assign` | 指派处理人（仅主管/管理员） |
| 工单 | `PUT /api/biz/tickets/{id}/status` | 状态流转 |
| 对话 | `POST /api/ai/chat/stream` | SSE 流式对话（含 RAG 引用与 Tool 事件） |
| 会话 | `GET /api/ai/sessions` / `/{id}/messages` | 历史会话与消息 |
| 反馈 | `POST /api/ai/feedback` | 点赞 (`1`) / 点踩 (`-1`) 与备注 |
| 统计 | `GET /api/stats/overview` | 总览 KPI、趋势、供应商占比、工单状态 |
| 统计 | `GET /api/stats/rag` | RAG 命中率、拒答率、无答案 Top 10 |
| 统计 | `GET /api/stats/tools` | Tool 调用分布、成功率、耗时排行 |

## SSE 事件协议 (`POST /api/ai/chat/stream`)

响应头：`Content-Type: text/event-stream;charset=UTF-8`、`Cache-Control: no-cache, no-transform`、`X-Accel-Buffering: no`。

- `event: meta` → `{ sessionId, messageId, traceId, modelName, provider }`
- `event: tool_start` → `{ callId, toolName, argsSummary }`
- `event: tool_end` → `{ callId, toolName, status, resultSummary, durationMs }`
- `event: citation` → `{ citations: [{ index, chunkId, kbId, docId, docName, pageNo, heading, snippet, score }] }`
- `event: delta` → `{ content }`
- `event: done` → `{ sessionId, messageId, promptTokens, completionTokens, ttftMs, totalMs, hitChunkCount, isRefused }`
- `event: error` → `{ code, message }`
