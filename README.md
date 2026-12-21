# 企业/团队知识库多端微服务与 AI Agent 平台 (`kb-agent-platform`)

基于 **Spring Cloud Alibaba + Vue 3 + uni-app（预留 HarmonyOS）** 的企业级智能知识库与工单协作平台。

## 目录结构

```text
kb-agent-platform/
├── backend/                  # Spring Boot 3.3.5 + Spring Cloud 2023.0.3 (Java 17 兼容)
│   ├── common-core/          # R<T>、全局异常、TraceID、JWT、SnowflakeId、向量/分片工具
│   ├── api-gateway/          # 8080: JWT 鉴权、Header 透传、限流、CORS、SSE 无缓冲透传
│   ├── system-service/       # 8081: RBAC 动态菜单、角色 AI 白名单、字典、模型路由、操作/AI 日志
│   ├── biz-service/          # 8082: 知识库与文档解析（PDF/DOCX/MD/TXT）、工单流转状态机
│   ├── ai-agent-service/     # 8083: RAG 混合检索、Model Router、5 个内置 Tool、SSE 流式接口
│   ├── stats-service/        # 8084: 运营 KPI、RAG 命中率/拒答 Top10、Tool 稳定性分析
│   └── sql/                  # MySQL 8.0 建表脚本 schema.sql 与种子数据 seed.sql
├── admin-web/                # Vue 3 + TypeScript + Vite + Element Plus + ECharts 管理后台
├── mobile-app/               # uni-app (Vue 3 + TypeScript) 多端用户端（H5/小程序/预留鸿蒙）
├── scripts/                  # 本地一键启停脚本 (start-local.ps1 / stop-local.ps1)
├── docs/                     # 启动指南、API/SSE 契约与 Postman 集合
├── docker-compose.yml        # 可选 Docker 中间件编排
└── .env.example              # 环境变量模板（严禁提交真实密钥）
```

## 默认演示账号

| 用户名 | 密码 | 角色 | 权限差异说明 |
| --- | --- | --- | --- |
| `admin` | `Admin@123` | 超级管理员 (`ADMIN`) | 全量菜单、全量知识库、全部 5 个 Agent Tool |
| `support` | `Support@123` | 客服主管 (`SUPPORT_LEAD`) | 看板/问答/知识库/工单、可上传与指派、全库 + 5 Tool |
| `employee` | `User@123` | 普通员工 (`EMPLOYEE`) | 看板/问答/工单、仅授权 `KB 1`（员工制度）、无 `assign_ticket` |

## 快速启动（零依赖 `local` 模式）

```powershell
# 1. 启动 5 个后端微服务（自动初始化 H2 MySQL 兼容库与种子数据）
powershell -ExecutionPolicy Bypass -File .\scripts\start-local.ps1 -Profile local

# 2. 启动 Vue 3 管理后台（http://localhost:5173）
cd admin-web
npm install
npm run dev

# 3. 联调结束后一键停止所有后端进程
powershell -ExecutionPolicy Bypass -File .\scripts\stop-local.ps1
```

更多模式（对接本机 **MySQL 8.0**、**Nacos 2.2.2**、**Redis**、**Ollama**、远程 **OpenAI/DashScope** API 及 **uni-app / 鸿蒙**）请查阅 [LOCAL_START_GUIDE.md](docs/LOCAL_START_GUIDE.md)。
