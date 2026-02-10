# 那就战！世界统一模拟器

这是一个前后端分离的策略模拟项目。

- 前端：Vue 3 + Vite，负责页面展示、玩家输入和地图交互。
- 后端：Node.js 原生 HTTP 服务，负责存档、推进天数、建设、科技、外交、战争、事件和 AI 国家行为结算。
- 数据库：PostgreSQL，负责保存游戏存档。
- 共享规则：`shared/` 保存游戏数据和游戏引擎，前端和后端共用同一份规则。

## 启动开发环境

先准备环境变量：

```sh
copy .env.example .env
```

然后根据本机 PostgreSQL 配置修改 `.env` 里的 `DATABASE_URL`。

初始化数据库表：

```sh
npm run db:init
```

先启动后端：

```sh
npm run server
```

再另开一个终端启动前端：

```sh
npm run dev
```

前端开发服务器会把 `/api` 请求代理到：

```text
http://localhost:8787
```

## 常用命令

```sh
npm install
npm run db:init
npm run server
npm run dev
npm run build
```

## 项目结构

```text
src/
  components/      前端通用组件
  pages/           前端页面
  services/        前端 API 客户端
  data/            兼容入口，转发到 shared
  utils/           兼容入口，转发到 shared

server/
  index.js         后端入口
  db/              PostgreSQL 连接、建表 SQL、初始化脚本
  repositories/    数据库存取层
  routes/          接口路由
  services/        后端业务逻辑和存档服务
  lib/             HTTP、错误处理、路由工具
  config/          环境变量读取

shared/
  gameData.js      国家、地图、建筑、科技、事件等基础数据
  gameEngine.js    游戏结算规则
```

## 后端存档

当前后端存档使用 PostgreSQL，默认连接串：

```text
postgres://postgres:postgres@localhost:5432/world_unification_game
```

可以通过 `.env` 中的 `DATABASE_URL` 修改。

建表 SQL 位于：

```text
server/db/schema.sql
```

## AI 事件文案

后端已经预留 AI 事件文案接口：

```text
POST /api/ai-events/generate-text
```

如果没有配置 OpenAI Key，会返回本地兜底文案。

可在 `.env` 或 `server/.env` 中配置：

```sh
OPENAI_API_KEY=你的 key
OPENAI_MODEL=你要使用的模型
```
