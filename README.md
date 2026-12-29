<div align="center">

# 企业/团队知识库多端微服务与 AI Agent 协作平台

**`kb-agent-platform`** — 集 **RAG 带权混合检索**、**受权限约束 Agent 工具编排**、**全链路 TraceID 审计** 与 **多端协同（Web / uni-app / HarmonyOS 原生）** 于一体的企业级全栈项目

<p>
  <img alt="Java 17" src="https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white" />
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?style=flat-square&logo=springboot&logoColor=white" />
  <img alt="Spring Cloud" src="https://img.shields.io/badge/Spring%20Cloud-2023.0.3-6DB33F?style=flat-square&logo=spring&logoColor=white" />
  <img alt="Vue 3" src="https://img.shields.io/badge/Vue-3.5-4FC08D?style=flat-square&logo=vuedotjs&logoColor=white" />
  <img alt="TypeScript" src="https://img.shields.io/badge/TypeScript-5.x-3178C6?style=flat-square&logo=typescript&logoColor=white" />
  <img alt="uni-app" src="https://img.shields.io/badge/uni--app-H5%20%7C%20MP--Weixin-2B9939?style=flat-square" />
  <img alt="HarmonyOS" src="https://img.shields.io/badge/HarmonyOS-ArkTS%20%7C%20ArkUI-0A59F7?style=flat-square" />
  <img alt="MySQL 8" src="https://img.shields.io/badge/MySQL%208.0%20%2F%20H2-dual%20profile-4479A1?style=flat-square&logo=mysql&logoColor=white" />
</p>

[架构拓扑](#总体架构拓扑) · [核心链路](#核心链路与流程图) · [功能矩阵](#核心功能矩阵) · [快速启动](#快速启动) · [API 契约](docs/API_AND_SSE.md) · [启动指南](docs/LOCAL_START_GUIDE.md)

</div>

---

## 项目定位

不同于“只调一个大模型 API 的聊天壳子”，本项目面向 **企业内部知识问答 + 工单协作闭环** 场景：

- **权限精细到 AI 资源层**：在传统 RBAC 菜单与 `v-perm` 按钮权限之上，新增角色级知识库 `kb_id` 与 Agent `Tool` 白名单，越权请求在后端直接拦截并落入审计日志。
- **回答可溯源、无依据拒答**：RAG 检索融合余弦向量与中文词法打分，回答以 `[1][2]` 标注出处切片；无命中且无需调用工具时返回标准化兜底文案并引导一键转人工工单。
- **多端统一、本地友好**：一套 Spring Cloud 网关与 REST + SSE 契约同时支撑 **Vue 3 管理后台**、**uni-app 用户端** 与 **HarmonyOS 原生客户端（ArkTS / ArkUI）**；提供 `local / mysql / nacos` 三套 Profile，免 Docker 即可本地一键跑通。

---

## 总体架构拓扑

```mermaid
flowchart TB
    subgraph Clients["多端接入层"]
        direction LR
        WEB["管理后台 admin-web<br/>Vue 3 + Element Plus + ECharts<br/>:5173"]
        UNI["多端用户端 mobile-app<br/>uni-app (H5 / 微信小程序)<br/>:5174"]
        HM["鸿蒙原生端 harmony-app<br/>ArkTS + ArkUI + Stage 模型<br/>requestInStream SSE"]
    end

    GW["api-gateway (:8080)<br/>Spring Cloud Gateway (WebFlux)<br/>JWT 校验 · Header 防伪造清洗 · X-Trace-Id · 限流 · CORS · SSE 无缓冲 (120s)"]

    subgraph Services["微服务层 (Spring Boot 3.3.5 + Spring Cloud 2023.0.3)"]
        direction LR
        SYS["system-service (:8081)<br/>RBAC / 动态菜单 / AI 白名单<br/>字典 / 模型路由 / 双轨日志"]
        BIZ["biz-service (:8082)<br/>知识库 / 文档解析<br/>工单 CRUD 与状态机"]
        AI["ai-agent-service (:8083)<br/>混合 RAG / Model Router<br/>5 个内置 Tool / SSE 流"]
        ST["stats-service (:8084)<br/>KPI 总览 / RAG 质量<br/>Tool 稳定性排行"]
    end

    CORE["common-core (公共模块)<br/>R&lt;T&gt; · 全局异常 · JwtUtil · SnowflakeId · TraceID · TextChunker · VectorMath"]

    subgraph Infra["数据存储与模型适配层"]
        direction LR
        DB[("H2 (local) / MySQL 8.0<br/>21 张核心表")]
        MID["Nacos 2.2.2 (可选)<br/>Redis 7 (可选)"]
        VEC["内嵌余弦+词法检索<br/>可选 Qdrant 向量库"]
        LLM["Model Router<br/>Mock / OpenAI Compat<br/>DashScope / Ollama"]
    end

    WEB & UNI & HM -->|"REST + Bearer JWT / SSE"| GW
    GW --> SYS & BIZ & AI & ST
    Services -.->|"依赖"| CORE
    SYS & BIZ & AI & ST --> DB
    SYS & BIZ & AI & ST -.->|"nacos profile"| MID
    AI --> VEC
    AI --> LLM
    BIZ -->|"异步切片回调 /internal/rag/ingest"| AI
    AI -->|"内部令牌 /internal/tickets"| BIZ
    AI -->|"内部令牌 /internal/ai-perms"| SYS

    classDef client fill:#0f2942,stroke:#38bdf8,color:#f0f9ff,stroke-width:1.5px;
    classDef gateway fill:#1e293b,stroke:#60a5fa,color:#ffffff,stroke-width:2px;
    classDef svc fill:#16243a,stroke:#34d399,color:#ecfdf5,stroke-width:1.5px;
    classDef core fill:#26263a,stroke:#a78bfa,color:#f5f3ff,stroke-dasharray:4 3;
    classDef infra fill:#1f2937,stroke:#fbbf24,color:#fef3c7,stroke-width:1px;

    class WEB,UNI,HM client;
    class GW gateway;
    class SYS,BIZ,AI,ST svc;
    class CORE core;
    class DB,MID,VEC,LLM infra;
```

---

## 核心链路与流程图

### 1. RAG 混合检索与 Agent 工具编排时序

```mermaid
sequenceDiagram
    autonumber
    participant C as 客户端 (Web / uni-app / HarmonyOS)
    participant G as api-gateway (:8080)
    participant A as ai-agent-service (:8083)
    participant S as system-service (:8081)
    participant B as biz-service (:8082)
    participant M as Model Router (LLM / Mock)

    C->>G: POST /api/ai/chat/stream (Bearer JWT)
    G->>G: 校验 JWT · 清洗伪造头 · 生成 X-Trace-Id · 禁用缓冲
    G->>A: 转发请求与可信用户/角色 Header
    A-->>C: SSE event: meta (sessionId / messageId / traceId / modelName)
    A->>S: GET /internal/ai-perms (roleIds, X-Internal-Token)
    S-->>A: allowedKbIds + allowedTools 白名单

    A-->>C: SSE event: tool_start (callId / toolName / argsSummary)
    alt 知识检索 (search_knowledge_base)
        A->>A: 校验授权 kb_id → 余弦向量 + 中文词法混合打分 → 阈值过滤
        A-->>C: SSE event: tool_end + event: citation ([1][2] 切片出处)
    else 工单操作 (create / query / list / assign)
        A->>A: 二次校验 allowedTools · 限 5 步 / 10s 超时 / 重复 2 次熔断
        A->>B: /internal/tickets/** (透传 X-Trace-Id + X-User-*)
        B-->>A: 工单结果或权限拒绝 (DENIED)
        A-->>C: SSE event: tool_end (status / durationMs / resultSummary)
    end

    A->>M: 流式生成 grounded 回答 (远程失败自动降级 Mock)
    loop 增量分片
        M-->>A: token chunk
        A-->>C: SSE event: delta
    end
    A->>A: 写入 ai_message 与 ai_call_log (TTFT / Token / 命中切片 / 状态)
    A-->>C: SSE event: done
```

### 2. 文档异步解析与切片向量化流水线

```mermaid
flowchart LR
    UP["后台上传文档<br/>PDF / DOCX / MD / TXT"] --> SAVE["biz-service 落盘<br/>写入 kb_document (PENDING)"]
    SAVE --> EXT["文本提取<br/>PDFBox 3 / POI 5 / UTF-8"]
    EXT --> TRY{"回调 ai-agent<br/>/internal/rag/ingest"}
    TRY -->|"可达"| EMB["语义切片 (600字/重叠100)<br/>远程 Embedding 或 128d 本地向量"]
    TRY -->|"不可达 (降级)"| LOC["biz-service 本地切片<br/>+ 128d 归一化向量"]
    EMB --> STORE["写入 kb_chunk<br/>可选同步 Qdrant<br/>更新状态 READY"]
    LOC --> STORE

    classDef step fill:#16243a,stroke:#60a5fa,color:#f8fafc,stroke-width:1.2px;
    classDef dec fill:#2e2412,stroke:#fbbf24,color:#fef3c7,stroke-width:1.2px;
    class UP,SAVE,EXT,EMB,LOC,STORE step;
    class TRY dec;
```

---

## 核心功能矩阵

| 领域 | 落地模块 | 关键能力 |
| --- | --- | --- |
| **认证与权限** | `system-service` + `admin-web` | JWT 登录、动态菜单树与路由注册、`v-perm` 按钮级指令、角色 **KB / Tool AI 白名单抽屉** |
| **知识库与 RAG** | `biz-service` + `ai-agent-service` | 多格式上传解析、重切片、切片溯源抽屉、带权混合检索、`[1][2]` 引用与拒答兜底 |
| **工单协作** | `biz-service` | 手动 / Agent 自动建单（`TK+日期+流水`）、权限隔离、指派处理人、状态机与流转时间线 |
| **Agent 护栏** | `ai-agent-service` | 二次白名单校验、单轮上限 `5` 步、单工具超时 `10s`、相同调用超过 `2` 次强制熔断 |
| **模型与审计** | `system-service` + `ai-agent-service` | `mock / openai_compat / dashscope / ollama` 动态切换（仅存环境变量名，禁明文 `sk-`）、`@OperLog` AOP 与 `TraceID` 调用链 |
| **数据看板** | `stats-service` + ECharts | 对话量与 Token 趋势、供应商占比、RAG 命中/拒答率、无答案 Top 10、Tool 成功率/耗时排行 |
| **多端用户端** | `mobile-app` + `harmony-app` | **uni-app**（H5 / 微信小程序条件编译）+ **HarmonyOS 原生**（`ArkTS / ArkUI`、`Preferences` 持久化、键盘避让、下拉刷新、浮空胶囊发送栏） |

### 内置 5 个 Agent Tool

| Tool Name | 职责 | 权限范围 |
| --- | --- | --- |
| `search_knowledge_base` | 在授权 `kb_id` 范围内混合检索并返回带引用切片 | 全部登录角色 |
| `create_ticket` | 自动抽取标题/分类/优先级并真实落库生成工单 | 全部登录角色 |
| `query_ticket_status` | 按工单号查询状态、处理人与最新进展 | 本人 / 处理人 / 主管 / 管理员 |
| `list_my_tickets` | 分页查询当前用户的未完成或历史工单 | 全部登录角色 |
| `assign_ticket` | 将指定工单指派给处理人并记录流转日志 | 仅限客服主管 / 管理员 |

---

## 三套运行 Profile

| Profile | 数据库 | 注册中心 / 缓存 | 适用场景 |
| --- | --- | --- | --- |
| **`local`（默认）** | H2（`MODE=MySQL` + `AUTO_SERVER`） | 直连免启动 | 零中间件秒开演示，不占后台资源 |
| **`mysql`** | MySQL 8.0 | 直连免启动 | 对接本机手动启停的 MySQL |
| **`nacos`** | MySQL 8.0 | Nacos 2.2.2（`lb://`）+ 可选 Redis / Qdrant | 标准微服务集群联调与生产配置 |

---

## 目录结构

<details open>
<summary>展开查看完整工程目录</summary>

```text
kb-agent-platform/
├── backend/                  # Spring Boot 3.3.5 + Spring Cloud 2023.0.3 (Java 17)
│   ├── common-core/          # R<T>、全局异常、TraceID、JWT、SnowflakeId、向量/分片工具
│   ├── api-gateway/          # 8080: JWT 鉴权、Header 透传、限流、CORS、SSE 无缓冲透传
│   ├── system-service/       # 8081: RBAC 动态菜单、角色 AI 白名单、字典、模型路由、审计日志
│   ├── biz-service/          # 8082: 知识库与文档解析（PDF/DOCX/MD/TXT）、工单流转状态机
│   ├── ai-agent-service/     # 8083: RAG 混合检索、Model Router、5 个内置 Tool、SSE 流式接口
│   ├── stats-service/        # 8084: 运营 KPI、RAG 命中率/拒答 Top10、Tool 稳定性分析
│   └── sql/                  # MySQL 8.0 建表脚本 schema.sql 与种子数据 seed.sql
├── admin-web/                # Vue 3 + TypeScript + Vite + Element Plus + ECharts 管理后台
├── mobile-app/               # uni-app (Vue 3 + TypeScript) 多端用户端（H5 / 微信小程序）
├── harmony-app/              # HarmonyOS 原生客户端（ArkTS / ArkUI / Stage 模型 / SSE）
├── scripts/                  # 本地一键启停脚本 (start-local.ps1 / stop-local.ps1)
├── docs/                     # 启动指南、API/SSE 契约与 Postman 集合
├── docker-compose.yml        # 可选 Docker 中间件编排
└── .env.example              # 环境变量模板（严禁提交真实密钥）
```

</details>

---

## 默认演示账号

| 用户名 | 密码 | 角色 | 权限差异说明 |
| --- | --- | --- | --- |
| `admin` | `Admin@123` | 超级管理员 (`ADMIN`) | 全量菜单、全量知识库、全部 5 个 Agent Tool |
| `support` | `Support@123` | 客服主管 (`SUPPORT_LEAD`) | 看板/问答/知识库/工单、可上传与指派、全库 + 5 Tool |
| `employee` | `User@123` | 普通员工 (`EMPLOYEE`) | 看板/问答/工单、仅授权 `KB 1`（员工制度）、无 `assign_ticket` |

---

## 快速启动

### 1. 后端微服务（零依赖 `local` 模式）

```powershell
# 启动 5 个微服务（首次自动建表并导入种子数据）
powershell -ExecutionPolicy Bypass -File .\scripts\start-local.ps1 -Profile local

# 停止并释放 8080–8084 端口
powershell -ExecutionPolicy Bypass -File .\scripts\stop-local.ps1
```

### 2. Vue 3 管理后台 (`:5173`)

```powershell
cd admin-web
npm install
npm run dev
```

### 3. uni-app 多端用户端 (`:5174`)

```powershell
cd mobile-app
npm install --legacy-peer-deps
npm run dev:h5
```

### 4. HarmonyOS 原生客户端 (`harmony-app/`)

使用 **DevEco Studio** 打开 `harmony-app/`（建议置于纯英文路径如 `D:\HarmonyOS\Projects\KbAgentHarmony`）：
- **离线预览**：点击右侧 `Previewer`，在登录页点 **「离线演示预览」** 即可体验流式问答、工具卡片、引用展开、工单与 5 Tab。
- **真实联调**：启动后端后，在登录页「配置后端网关地址」或「我的」页面填写电脑局域网 IP（如 `http://192.168.x.x:8080`，模拟器中勿填 `127.0.0.1`），用演示账号登录即可。

---

## 文档与扩展

- [LOCAL_START_GUIDE.md](docs/LOCAL_START_GUIDE.md)：对接 `MySQL 8.0`、`Nacos 2.2.2`、`Redis`、`Qdrant`、`Ollama` 与远程 API 的完整指引
- [API_AND_SSE.md](docs/API_AND_SSE.md)：全量 REST 接口清单与 7 类 SSE 事件协议
- [postman-collection.json](docs/postman-collection.json)：可直接导入调试的接口集合
