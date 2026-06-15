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

## Windows 一键运行

项目根目录提供了两组 `.bat` 文件，推荐使用英文文件名，避免 Windows 命令行编码问题：

- `setup-build.bat` / `首次准备并打包.bat`：第一次使用时运行，会安装依赖、初始化数据库表、打包前端。
- `start-game.bat` / `一键启动游戏.bat`：日常启动时运行，会启动后端服务和打包后的前端页面。

使用前请确认：

1. 已安装 Node.js 20 或更高版本。
2. PostgreSQL 已启动。
3. `.env` 已填写数据库连接和 AI Key。

启动后浏览器会打开：

```text
http://localhost:4173
```

关闭游戏时，关闭 bat 打开的“后端服务”和“前端页面”两个命令窗口即可。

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

后端已经接入 AI 事件文案生成。AI 只负责生成标题、描述、公开情报和结果文本，不直接修改游戏数值。

```text
POST /api/ai-events/generate-text
```

游戏推进天数时，后端会自动检查这次新发生的 AI 国家随机事件，并调用该服务生成文案。如果没有配置 API Key，或者调用失败，会自动使用本地兜底文案，不影响游戏继续运行。

可在 `.env` 或 `server/.env` 中配置：

```sh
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

注意：不要把真实 API Key 提交到 Git。

检查后端是否真的连上模型接口：

```sh
npm run ai:test
```

如果连接成功，后续 AI 国家事件会优先使用模型生成文案；如果失败，会显示失败原因并继续使用本地兜底文案。

本地 Ollama 不需要 API Key，也不需要代理。请先确认已经运行：

```sh
ollama run qwen3.5:4b
```

如果改回云端模型，且测试提示命令行无法连接模型接口，但浏览器能访问，通常是后端 Node 进程没有走你的代理/VPN。可以把代理软件里的 HTTP/Mixed 端口填到 `OPENAI_PROXY_URL`，例如：

```sh
OPENAI_PROXY_URL=http://127.0.0.1:7890
```

注意：`OPENAI_PROXY_URL` 是代理端口；`OPENAI_BASE_URL` 是 OpenAI 兼容 API 地址。不要把这两个填反。
