import { handleError, readJsonBody, sendJson } from './http.js'

export function createRouter() {
  const routes = []

  function add(method, pattern, handler) {
    routes.push({ method, pattern, handler })
  }

  async function handle(req, res) {
    const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`)
    const route = routes.find((item) => item.method === req.method && item.pattern.test(url.pathname))

    if (!route) {
      sendJson(res, 404, { ok: false, error: { message: '接口不存在。' } })
      return
    }

    try {
      const match = route.pattern.exec(url.pathname)
      const params = match?.groups || {}
      const body = await readJsonBody(req)
      const result = await route.handler({ req, url, params, body })
      if (result === undefined) return
      sendJson(res, result.status || 200, {
        ok: true,
        ...(result.body || {}),
      })
    } catch (error) {
      handleError(res, error)
    }
  }

  return {
    get: (pattern, handler) => add('GET', pattern, handler),
    post: (pattern, handler) => add('POST', pattern, handler),
    put: (pattern, handler) => add('PUT', pattern, handler),
    delete: (pattern, handler) => add('DELETE', pattern, handler),
    handle,
  }
}
