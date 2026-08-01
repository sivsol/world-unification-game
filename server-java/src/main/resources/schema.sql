-- 世界统一模拟器 Java 后端数据库表结构
-- 与 Node 版 server/db/schema.sql 保持一致

CREATE TABLE IF NOT EXISTS game_saves (
  id UUID PRIMARY KEY,
  name TEXT NOT NULL,
  player_nation_id TEXT NOT NULL,
  difficulty_id TEXT NOT NULL,
  state JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_game_saves_updated_at
  ON game_saves (updated_at DESC);
