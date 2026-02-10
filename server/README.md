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
- `POST /api/ai-events/generate-text`：AI 事件文案生成占位接口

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

1. 没有配置 `OPENAI_API_KEY` 或 `OPENAI_MODEL`：返回本地兜底文案。
2. 配置后：调用 OpenAI Responses API，并要求返回固定 JSON 字段。

推荐在 `.env` 或 `server/.env` 中配置：

```bash
OPENAI_API_KEY=你的 key
OPENAI_MODEL=你要使用的模型
```

注意：AI 只生成标题和描述，不直接改变游戏数值。数值仍由本地规则引擎结算。
