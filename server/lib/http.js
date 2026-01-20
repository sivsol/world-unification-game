import { HttpError } from './errors.js'

const MAX_BODY_BYTES = 1024 * 1024 * 4

export function setCorsHeaders(res) {
  res.setHeader('Access-Control-Allow-Origin', '*')
  res.setHeader('Access-Control-Allow-Methods', 'GET,POST,PUT,DELETE,OPTIONS')
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type,Authorization')
}

export function sendJson(res, status, payload) {
  setCorsHeaders(res)
  res.statusCode = status
  res.setHeader('Content-Type', 'application/json; charset=utf-8')
  res.end(JSON.stringify(payload))
}

export function sendNoContent(res) {
  setCorsHeaders(res)
  res.statusCode = 204
  res.end()
}

export async function readJsonBody(req) {
  if (req.method === 'GET' || req.method === 'DELETE') return {}

  let size = 0
  const chunks = []
  for await (const chunk of req) {
    size += chunk.length
    if (size > MAX_BODY_BYTES) throw new HttpError(413, '请求内容过大。')
    chunks.push(chunk)
  }

  const raw = Buffer.concat(chunks).toString('utf8').trim()
  if (!raw) return {}

  try {
    return JSON.parse(raw)
  } catch {
    throw new HttpError(400, '请求内容不是合法 JSON。')
  }
}

export function handleError(res, error) {
  const status = error instanceof HttpError ? error.status : 500
  const message = status === 500 ? '服务器内部错误。' : error.message
  sendJson(res, status, {
    ok: false,
    error: {
      message,
      details: error.details || null,
    },
  })
  if (status === 500) console.error(error)
}
