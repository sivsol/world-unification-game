# 那就战！世界统一模拟器

AI 多智能体国家模拟策略游戏。玩家选择一个国家进行回合制推演，AI 国家自动发展、互相攻伐，最终统一世界。集成大模型动态生成 AI 国家事件文案。

前后端分离架构：

- **前端** `frontend/`：Vue 3 + Vite，负责页面展示、玩家输入和地图交互
- **后端** `server-java/`：Spring Boot 3 + Java 17，负责存档、推进天数、建设、科技、外交、战争、事件和 AI 国家行为结算
- **数据库**：PostgreSQL，`game_saves` 单表 JSONB 存档

## 核心玩法规模

- 5 个国家 + 魔王城（M01），回合制推日
- 12 种建筑、14 项科技、26 种兵种
- 5 种国家行动、4 种外交行动
- 资源结算：食物 / 矿石 / 金币 / 木材 / 知识
- 战斗系统：兵种克制、地形、围攻判定
- 8 类玩家事件 + 13 类 AI 随机事件
- 胜负判定：统一世界或击破魔王城

## 技术栈

| 层 | 技术 |
| --- | --- |
| 前端 | Vue 3.5、Vite 8 |
| 后端 | Spring Boot 3.2、Spring Data JPA、Java 17 |
| 数据 | PostgreSQL（JSONB 存档） |
| AI | OpenAI 兼容 HTTP 客户端（支持 OpenAI / DashScope / Ollama 多 provider） |

## 快速启动

### 前置要求

- Node.js 20+（前端）
- JDK 17 + Maven（后端）
- PostgreSQL（需建库 `world_unification_game`）

### 1. 准备数据库

```sql
CREATE DATABASE world_unification_game;
```

后端首次启动会自动执行 `schema.sql` 建表（幂等）。

### 2. 启动后端

```bash
cd server-java
# 可选：复制环境变量模板并修改数据库连接
copy .env.example .env

mvn spring-boot:run
```

后端默认地址：http://localhost:8787

后端环境变量（可通过系统环境变量或 IDE 配置注入）：

```sh
DATABASE_URL=jdbc:postgresql://localhost:5432/world_unification_game
DB_USERNAME=postgres
DB_PASSWORD=postgres

# 可选：AI 事件文案（本地 Ollama 模式）
AI_EVENT_PROVIDER=ollama
AI_EVENT_API_MODE=chat
AI_EVENT_API_KEY_ENV=OLLAMA_API_KEY
AI_EVENT_REQUIRES_API_KEY=false
OPENAI_MODEL=qwen3.5:4b
OPENAI_BASE_URL=http://127.0.0.1:11434
```

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev
```

前端开发服务器会把 `/api` 请求代理到 `http://localhost:8787`，浏览器打开 http://localhost:5173。

### Windows 一键启动

根目录的 `start-game.bat` 会同时启动前端和后端（需已装 Node.js、JDK17、Maven，且 PostgreSQL 已建库）。

## 项目结构

```text
world-unification-game/
├── frontend/                 # 前端（Vue 3 + Vite）
│   ├── src/
│   │   ├── components/       # 通用组件
│   │   ├── pages/            # 页面
│   │   ├── services/         # API 客户端（gameApi.js）
│   │   ├── data/             # 游戏静态数据（gameData.js）
│   │   └── utils/            # 展示计算引擎（gameEngine.js）
│   ├── package.json
│   └── vite.config.js        # /api 代理到 8787
├── server-java/              # 后端（Spring Boot 3）
│   ├── src/main/java/com/wugame/
│   │   ├── controller/       # REST 接口
│   │   ├── service/          # 业务服务 + AI 文案
│   │   ├── engine/           # 游戏引擎（结算规则）
│   │   ├── data/             # 静态数据（Java 配置类）
│   │   ├── model/            # 领域对象（与 JS 存档字段对齐）
│   │   ├── entity/           # JPA 实体
│   │   └── repository/       # 数据访问
│   └── src/main/resources/
│       ├── application.yml
│       └── schema.sql
└── start-game.bat            # Windows 一键启动
```

## AI 事件文案

后端已接入 AI 事件文案生成。AI 只负责生成标题、描述、公开情报和结果文本，**不直接修改游戏数值**——数值始终由本地规则引擎结算。

游戏推进天数时，后端会自动为"新发生的 AI 事件"生成文案。未配置 API Key、请求失败或模型返回异常时，自动降级到本地兜底文案库，不影响游戏运行。

接口：

```text
GET  /api/ai-events/status       # AI 配置状态
POST /api/ai-events/test         # AI 连通测试
POST /api/ai-events/generate-text # 生成事件文案
```

本地 Ollama 不需要 API Key，启动后确认模型已拉取：

```sh
ollama run qwen3.5:4b
```

云端模型（如 DashScope 千问）通过 `OPENAI_BASE_URL` / `DASHSCOPE_API_KEY` 配置。

> 注意：不要把真实 API Key 提交到 Git（`.env` 已在 `.gitignore` 中忽略）。
