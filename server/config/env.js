import { existsSync, readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const rootDir = fileURLToPath(new URL('../../', import.meta.url))
const envFiles = [
  new URL('../../.env', import.meta.url),
  new URL('../.env', import.meta.url),
]

for (const fileUrl of envFiles) {
  if (!existsSync(fileUrl)) continue
  const content = readFileSync(fileUrl, 'utf8')
  for (const line of content.split(/\r?\n/)) {
    const trimmed = line.trim()
    if (!trimmed || trimmed.startsWith('#')) continue
    const separator = trimmed.indexOf('=')
    if (separator <= 0) continue
    const key = trimmed.slice(0, separator).trim()
    const rawValue = trimmed.slice(separator + 1).trim()
    const value = rawValue.replace(/^['"]|['"]$/g, '')
    if (key && process.env[key] == null) process.env[key] = value
  }
}

export const env = {
  rootDir,
  port: Number(process.env.PORT || 8787),
  databaseUrl: process.env.DATABASE_URL || 'postgres://postgres:123456@localhost:5432/world_unification_game',
  databaseSsl: process.env.DATABASE_SSL === 'true',
  openaiApiKey: process.env.OPENAI_API_KEY || '',
  openaiModel: process.env.OPENAI_MODEL || '',
}
