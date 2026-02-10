import { readFile } from 'node:fs/promises'
import { Pool } from 'pg'
import { env } from '../config/env.js'

let pool = null

export function getPool() {
  if (!pool) {
    pool = new Pool({
      connectionString: env.databaseUrl,
      ssl: env.databaseSsl ? { rejectUnauthorized: false } : false,
    })
  }
  return pool
}

export async function query(text, params = []) {
  return getPool().query(text, params)
}

export async function initializeDatabase() {
  const schema = await readFile(new URL('./schema.sql', import.meta.url), 'utf8')
  await query(schema)
}

export async function checkDatabaseConnection() {
  const result = await query('SELECT NOW() AS now')
  return result.rows[0]?.now || null
}

export async function closeDatabase() {
  if (!pool) return
  await pool.end()
  pool = null
}

