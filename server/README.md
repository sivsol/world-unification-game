# 后端架构说明

这个目录是“游戏世界运行器”的后端骨架，当前不依赖 Express/Prisma，使用 Node 原生 HTTP 服务，并使用 PostgreSQL 保存游戏存档。

## 环境变量

可以在项目根目录 `.env` 或 `server/.env` 中配置：

```bash
PORT=8787
DATABASE_URL=postgres://postgres:postgres@localhost:5432/world_unification_game
DATABASE_SSL=false
```

## 启动

第一次使用前先初始化数据库表：

```bash
npm run db:init
```

```bash
npm run server
```

开发时可以使用：

```bash
npm run dev:server
```

默认端口：`8787`。

## 核心接口

- `GET /api/health`：健康检查
- `GET /api/games`：存档列表
- `POST /api/games`：创建新游戏
- `GET /api/games/:id`：读取游戏
- `PUT /api/games/:id`：替换游戏状态
- `DELETE /api/games/:id`：删除游戏
- `POST /api/games/:id/advance-day`：推进游戏天数
- `POST /api/games/:id/actions/build`：开始建设
- `POST /api/games/:id/actions/research`：开始研究
- `POST /api/games/:id/actions/update-workers`：分配建筑人口
- `POST /api/games/:id/actions/update-policy`：更新政策
- `POST /api/games/:id/actions/national`：国家行动
- `POST /api/games/:id/actions/diplomacy`：外交行动
- `POST /api/games/:id/actions/attack`：发动战争
- `POST /api/games/:id/events/:eventId/resolve`：处理玩家事件
- `GET /api/ai-events/status`：AI 接口配置状态
- `POST /api/ai-events/test`：AI 接口连通测试
- `POST /api/ai-events/generate-text`：AI 事件文案生成

## 存档

当前存档写入 PostgreSQL 的 `game_saves` 表。

表结构位于：

```text
server/db/schema.sql
```

数据库访问层位于：

```text
server/repositories/gameRepository.js
```

## AI 文案接口

当前 AI 接口支持两种模式：

1. 没有配置 API Key 或模型：返回本地兜底文案。
2. 配置后：调用模型兼容接口，并要求返回固定 JSON 字段。
3. 游戏推进天数时，新发生的 AI 国家随机事件会自动尝试生成 AI 文案。

推荐在 `.env` 或 `server/.env` 中配置：

```bash
OLLAMA_API_KEY=
AI_EVENT_PROVIDER=ollama
AI_EVENT_API_MODE=chat
AI_EVENT_API_KEY_ENV=OLLAMA_API_KEY
AI_EVENT_REQUIRES_API_KEY=false
OPENAI_MODEL=qwen3.5:4b
OPENAI_BASE_URL=http://127.0.0.1:11434/v1
OPENAI_PROXY_URL=
AI_EVENT_TEXT_ENABLED=true
AI_EVENT_TEXT_TIMEOUT_MS=12000
AI_EVENT_TEST_TIMEOUT_MS=30000
```

注意：AI 只生成标题和描述，不直接改变游戏数值。数值仍由本地规则引擎结算。

可以通过下面两个接口检查 AI 是否真正接入：

- `GET /api/ai-events/status`：查看是否配置了 Key、模型、当前 provider。
- `POST /api/ai-events/test`：真正向模型接口发起一次测试请求。

也可以直接运行：

```bash
npm run ai:test
```

本地 Ollama 不需要 API Key，也不需要代理。请先确认已经运行：

```bash
ollama run qwen3.5:4b
```

如果改回云端模型，且测试提示命令行无法连接模型接口，但浏览器能访问，通常是后端 Node 进程没有走你的代理/VPN。可以把代理软件里的 HTTP/Mixed 端口填到 `OPENAI_PROXY_URL`，例如：

```bash
OPENAI_PROXY_URL=http://127.0.0.1:7890
```

注意：`OPENAI_PROXY_URL` 是代理端口；`OPENAI_BASE_URL` 是 OpenAI 兼容 API 地址。不要把这两个填反。
