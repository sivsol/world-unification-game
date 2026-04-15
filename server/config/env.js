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

export const DEFAULT_OPENAI_MODEL = 'gpt-4.1-mini'
export const DEFAULT_DASHSCOPE_MODEL = 'qwen3.6-flash'

const aiEventTextTimeoutMs = Number(process.env.AI_EVENT_TEXT_TIMEOUT_MS || 12000)
const aiEventTestTimeoutMs = Number(process.env.AI_EVENT_TEST_TIMEOUT_MS || 30000)
const openaiBaseUrl = (process.env.OPENAI_BASE_URL || 'https://api.openai.com/v1').replace(/\/+$/, '')
const openaiProxyUrl = normalizeProxyUrl(process.env.OPENAI_PROXY_URL || process.env.HTTPS_PROXY || process.env.HTTP_PROXY || '')
const aiEventApiMode = normalizeApiMode(process.env.AI_EVENT_API_MODE || inferApiMode(openaiBaseUrl))
const aiEventApiKeyEnv = process.env.AI_EVENT_API_KEY_ENV || inferApiKeyEnv(openaiBaseUrl)

export const env = {
  rootDir,
  port: Number(process.env.PORT || 8787),
  databaseUrl: process.env.DATABASE_URL || 'postgres://postgres:123456@localhost:5432/world_unification_game',
  databaseSsl: process.env.DATABASE_SSL === 'true',
  aiEventProvider: process.env.AI_EVENT_PROVIDER || inferProvider(openaiBaseUrl),
  aiEventApiMode,
  aiEventApiKeyEnv,
  openaiApiKey: process.env[aiEventApiKeyEnv] || '',
  openaiModel: process.env.OPENAI_MODEL || inferDefaultModel(openaiBaseUrl),
  openaiBaseUrl,
  openaiProxyUrl,
  aiEventTextEnabled: process.env.AI_EVENT_TEXT_ENABLED !== 'false',
  aiEventTextTimeoutMs: Math.max(1000, Math.min(30000, Number.isFinite(aiEventTextTimeoutMs) ? aiEventTextTimeoutMs : 12000)),
  aiEventTestTimeoutMs: Math.max(3000, Math.min(60000, Number.isFinite(aiEventTestTimeoutMs) ? aiEventTestTimeoutMs : 30000)),
}

function inferProvider(baseUrl) {
  return isDashScopeBaseUrl(baseUrl) ? 'dashscope' : 'openai'
}

function inferApiMode(baseUrl) {
  return isDashScopeBaseUrl(baseUrl) ? 'chat' : 'responses'
}

function normalizeApiMode(value) {
  const mode = String(value || '').trim().toLowerCase()
  if (['chat', 'chat-completions', 'chat_completions'].includes(mode)) return 'chat'
  return 'responses'
}

function inferApiKeyEnv(baseUrl) {
  return isDashScopeBaseUrl(baseUrl) ? 'DASHSCOPE_API_KEY' : 'OPENAI_API_KEY'
}

function inferDefaultModel(baseUrl) {
  return isDashScopeBaseUrl(baseUrl) ? DEFAULT_DASHSCOPE_MODEL : DEFAULT_OPENAI_MODEL
}

function isDashScopeBaseUrl(baseUrl) {
  return /dashscope|aliyuncs\.com/i.test(baseUrl)
}

function normalizeProxyUrl(value) {
  let proxyUrl = String(value || '').trim()
  if (!proxyUrl) return ''

  proxyUrl = proxyUrl.replace(/^OPENAI_PROXY_URL\s*=\s*/i, '').trim()
  if (!/^[a-zA-Z][a-zA-Z\d+.-]*:\/\//.test(proxyUrl)) proxyUrl = `http://${proxyUrl}`

  return proxyUrl
}
