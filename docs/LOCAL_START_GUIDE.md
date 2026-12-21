# 本地手动启停指南

本指南适配“平时手动启停服务、避免电脑常驻中间件卡顿”的使用习惯，支持 3 套 Spring Profile。

## 模式一：`local`（默认，零中间件）

- 无需启动 MySQL、Redis、Nacos 或 Docker。
- 数据库使用 H2 文件库（`MODE=MySQL` + `AUTO_SERVER=TRUE`），首次启动 `system-service` 自动建表并导入种子数据，位于 `data/kb_platform.mv.db`。
- AI 模型默认使用内置 `mock` 演示模型，完整支持 RAG 切片引用角标、Agent 建单/查单/指派权限拦截与 SSE 流式打字机。

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\start-local.ps1 -Profile local
```

停止并释放全部内存：
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\stop-local.ps1
```

## 模式二：`mysql`（仅启动本机 MySQL 8.0）

1. 手动启动 Windows `MySQL` 服务（管理员 PowerShell）：
   ```powershell
   Start-Service MySQL
   ```
2. 导入建表与种子脚本：
   ```powershell
   mysql -u root -p < .\backend\sql\schema.sql
   mysql -u root -p < .\backend\sql\seed.sql
   ```
3. 设置数据库连接环境变量后启动：
   ```powershell
   $env:DB_PASSWORD="你的MySQL密码"
   powershell -ExecutionPolicy Bypass -File .\scripts\start-local.ps1 -Profile mysql -SkipBuild
   ```

## 模式三：`nacos`（对接本机 Nacos 2.2.2 + MySQL 8.0）

1. 启动本机已安装的 Nacos 2.2.2（单机模式）：
   ```powershell
   cd E:\download\tool\nacos-server-2.2.2\nacos\bin
   .\startup.cmd -m standalone
   ```
   控制台地址：`http://127.0.0.1:8848/nacos`（默认账号/密码 `nacos/nacos`）。
2. 确保 `MySQL` 服务已启动并已导入 `schema.sql` / `seed.sql`。
3. 如需开启 Redis / Qdrant，可按需启动本机 Docker 中的 `myredis` 或运行：
   ```powershell
   docker compose up -d redis qdrant
   ```
4. 启动微服务（Gateway 与路由自动切换为 `lb://service-name`）：
   ```powershell
   $env:DB_PASSWORD="你的MySQL密码"
   $env:NACOS_ADDR="127.0.0.1:8848"
   powershell -ExecutionPolicy Bypass -File .\scripts\start-local.ps1 -Profile nacos -SkipBuild
   ```

## 切换真实大模型（OpenAI 兼容 / 通义千问 / Ollama）

1. 切勿把真实 API Key 写入数据库或代码。
2. 在启动 PowerShell 中设置环境变量（参考 `.env.example`）：
   ```powershell
   $env:OPENAI_API_KEY="sk-..."
   # 或
   $env:DASHSCOPE_API_KEY="sk-..."
   ```
3. 登录管理后台 →「系统与审计 → 模型与 Prompt」→ 将对应配置点击「设为默认」，无需重启即可切换。
4. 本地 Ollama 部署后，直接在后台把「兜底-本地 Ollama Qwen2.5」设为默认即可（需确认 `http://127.0.0.1:11434` 可达）。

## 前端与多端运行

- **Vue 3 管理后台**：`cd admin-web && npm install && npm run dev`（访问 `http://localhost:5173`，Vite 已配置 `/api` 代理到 `8080` 网关）。
- **uni-app 用户端（H5）**：`cd mobile-app && npm install --legacy-peer-deps && npm run dev:h5`（访问 `http://localhost:5174`）。
- **微信小程序**：执行 `npm run dev:mp-weixin`，用微信开发者工具导入 `mobile-app/dist/dev/mp-weixin`，并取消域名校验。
- **HarmonyOS 预留验证**：将 `mobile-app/src/utils/stream.ts` 中的 `#ifdef APP-HARMONY` 块直接用 DevEco Studio HarmonyOS 模拟器运行，或通过华为云调试验证；后端保持标准 REST + SSE（`Authorization: Bearer <token>`）。
