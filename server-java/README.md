# 世界统一模拟器 · Java 后端（server-java）

用 Spring Boot 3 + Java 17 重写原 Node.js 后端的工程。**前端 Vue3 完全保留，接口契约不变**。

## 当前进度

| 模块 | 状态 | 说明 |
| --- | --- | --- |
| 工程骨架 | ✅ 完成 | Spring Boot 3.2.5 + JPA + PostgreSQL，可编译 |
| 领域模型 | ✅ 完成 | GameState/NationState/NodeState/Formation 等，字段与 JS 存档对齐 |
| 静态数据 | ✅ 完成 | 5 国/27 节点/26 兵种/12 建筑/14 科技/6 阵型/5 装备/国家行动/外交行动 |
| 核心引擎 | ✅ 完成 | `createNewGame`、`advanceOneDay`（含资源结算/建造/研究/AI） |
| 行动引擎 | ✅ 完成 | 建设/研究/国家行动/外交/政策/工人/编队/路线 |
| 战斗引擎 | ✅ 完成 | `resolvePlayerAttack`（三线战力/胜率/伤亡/占领/灭国/胜负判定） |
| AI 行动 | ✅ 完成 | `runAiStrategicTick`（AI 发展/研究/建设/扩张/进攻） |
| 事件系统 | ✅ 完成 | 8 个玩家事件 + 13 个 AI 事件（触发/加权选择/效果结算/情报记录） |
| 接口层 | ✅ 完成 | 全部接口已接引擎（含 attack、event resolve） |
| 测试 | ✅ 通过 | 11 个单元测试覆盖核心逻辑 |

## 目录结构

```text
server-java/
├── pom.xml
└── src/main/
    ├── java/com/wugame/
    │   ├── WorldUnificationApplication.java   # 启动类
    │   ├── controller/                        # REST 接口（URL 与 Node 版一致）
    │   ├── service/                           # 业务服务（读档→调引擎→写回）
    │   ├── engine/                            # 游戏引擎（对应 shared/gameEngine.js）
    │   ├── data/                              # 静态数据（对应 shared/gameData.js）
    │   ├── model/                             # 领域对象（对应 JS 存档 state 结构）
    │   ├── entity/                            # JPA 实体（game_saves 表）
    │   └── repository/                        # Spring Data JPA
    └── resources/
        ├── application.yml                    # 数据源配置（DATABASE_URL 环境变量）
        └── schema.sql                         # 建表 SQL
```

## 如何运行

### 1. 准备 PostgreSQL

```bash
psql -U postgres -c "CREATE DATABASE world_unification_game"
```

> 首次启动会自动执行 `schema.sql` 建表（`spring.sql.init`，幂等）。无需手动导入 SQL。

### 2. 设置环境变量

```bash
# 数据库连接（默认 postgres/postgres@localhost:5432/world_unification_game）
export DATABASE_URL="jdbc:postgresql://localhost:5432/world_unification_game"
export DB_USERNAME=postgres
export DB_PASSWORD=postgres

# （可选）AI 事件文案，本地 Ollama 模式：
export AI_EVENT_PROVIDER=ollama
export AI_EVENT_API_MODE=chat
export AI_EVENT_API_KEY_ENV=OLLAMA_API_KEY
export AI_EVENT_REQUIRES_API_KEY=false
export OPENAI_MODEL=qwen3.5:4b
export OPENAI_BASE_URL=http://127.0.0.1:11434
```

### 3. 启动后端

```bash
cd server-java
mvn spring-boot:run
```

后端默认地址：http://localhost:8787

### 4. 启动前端（与 Java 后端联调）

前端 Vite 已配置代理 `/api → http://localhost:8787`，无需改代码：

```bash
cd E:\world-unification-game
npm run dev
```

浏览器打开 http://localhost:5173 即可用 Java 后端跑完整游戏。

## 已实现接口（与前端 gameApi.js 完全对齐）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/games` | 存档列表 |
| POST | `/api/games` | 新建游戏 |
| GET | `/api/games/{id}` | 读取游戏 |
| PUT | `/api/games/{id}` | 替换游戏状态 |
| DELETE | `/api/games/{id}` | 删除游戏 |
| POST | `/api/games/{id}/advance-day` | 推进天数（含 AI 行动/事件/胜负） |
| POST | `/api/games/{id}/actions/build` | 开始建设 |
| POST | `/api/games/{id}/actions/research` | 开始研究 |
| POST | `/api/games/{id}/actions/update-workers` | 更新工人 |
| POST | `/api/games/{id}/actions/update-policy` | 更新政策 |
| POST | `/api/games/{id}/actions/formation` | 更新编队字段 |
| POST | `/api/games/{id}/actions/formation-type` | 更新阵型 |
| POST | `/api/games/{id}/actions/national` | 国家行动 |
| POST | `/api/games/{id}/actions/diplomacy` | 外交行动 |
| POST | `/api/games/{id}/actions/attack` | 发动战争 |
| POST | `/api/games/{id}/events/{eventId}/resolve` | 处理事件选择 |
| GET | `/api/ai-events/status` | AI 配置状态 |
| POST | `/api/ai-events/test` | AI 连通测试 |
| POST | `/api/ai-events/generate-text` | 生成事件文案 |
| GET | `/api/health` | 健康检查 |

## 测试

```bash
cd server-java
mvn test
```

14 个单元测试覆盖：新游戏创建、资源结算、建设/研究/政策、战斗、AI 行动、事件结算、胜负判定、AI 兜底文案。

## 关键设计

- **字段对齐**：领域模型字段名与 `shared/gameEngine.js` 的 state 结构完全一致，Jackson 直接反序列化 JSONB 存档，保证前端拿到数据无需映射
- **纯函数引擎**：引擎方法不修改入参，输入 GameState 返回新状态，便于测试
- **错误契约**：统一返回 `{ok:false, error:{message}}`，与 Node 版一致，前端无需改动
- **AI 文案兜底**：AI 只生成展示文案不改数值，未配置/失败时降级本地文案库，绝不影响游戏运行
