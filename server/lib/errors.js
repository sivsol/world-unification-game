export class HttpError extends Error {
  constructor(status, message, details = null) {
    super(message)
    this.name = 'HttpError'
    this.status = status
    this.details = details
  }
}

export function notFound(message = '资源不存在。') {
  return new HttpError(404, message)
}

export function badRequest(message = '请求参数不正确。', details = null) {
  return new HttpError(400, message, details)
}
