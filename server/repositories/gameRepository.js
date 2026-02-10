import { randomUUID } from 'node:crypto'
import { query } from '../db/postgres.js'
import { notFound } from '../lib/errors.js'

export async function listGameRecords() {
  const result = await query(`
    SELECT id, name, player_nation_id, difficulty_id, state, created_at, updated_at
    FROM game_saves
    ORDER BY updated_at DESC
  `)
  return result.rows.map(rowToRecord).map(toGameMeta)
}

export async function createGameRecord({ name, playerNationId, difficultyId, state }) {
  const id = randomUUID()
  const result = await query(
    `
      INSERT INTO game_saves (id, name, player_nation_id, difficulty_id, state)
      VALUES ($1, $2, $3, $4, $5::jsonb)
      RETURNING id, name, player_nation_id, difficulty_id, state, created_at, updated_at
    `,
    [id, name || '未命名存档', playerNationId, difficultyId, JSON.stringify(state)],
  )
  return rowToRecord(result.rows[0])
}

export async function readGameRecord(id) {
  const result = await query(
    `
      SELECT id, name, player_nation_id, difficulty_id, state, created_at, updated_at
      FROM game_saves
      WHERE id = $1
    `,
    [id],
  )
  if (!result.rows.length) throw notFound('没有找到这个游戏存档。')
  return rowToRecord(result.rows[0])
}

export async function writeGameRecord(record) {
  const result = await query(
    `
      UPDATE game_saves
      SET
        name = $2,
        player_nation_id = $3,
        difficulty_id = $4,
        state = $5::jsonb,
        updated_at = NOW()
      WHERE id = $1
      RETURNING id, name, player_nation_id, difficulty_id, state, created_at, updated_at
    `,
    [
      record.id,
      record.name || '未命名存档',
      record.playerNationId,
      record.difficultyId,
      JSON.stringify(record.state),
    ],
  )
  if (!result.rows.length) throw notFound('没有找到这个游戏存档。')
  return rowToRecord(result.rows[0])
}

export async function deleteGameRecord(id) {
  const result = await query('DELETE FROM game_saves WHERE id = $1', [id])
  if (!result.rowCount) throw notFound('没有找到这个游戏存档。')
}

export function toGameMeta(record) {
  return {
    id: record.id,
    name: record.name,
    playerNationId: record.playerNationId,
    difficultyId: record.difficultyId,
    day: record.state?.day ?? 1,
    gameOver: record.state?.gameOver || null,
    createdAt: serializeDate(record.createdAt),
    updatedAt: serializeDate(record.updatedAt),
  }
}

function rowToRecord(row) {
  return {
    id: row.id,
    name: row.name,
    playerNationId: row.player_nation_id,
    difficultyId: row.difficulty_id,
    state: row.state,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
  }
}

function serializeDate(value) {
  if (!value) return null
  if (value instanceof Date) return value.toISOString()
  return new Date(value).toISOString()
}

