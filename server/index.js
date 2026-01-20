import http from 'node:http'
import { fileURLToPath } from 'node:url'
import { env } from './config/env.js'
import { sendNoContent } from './lib/http.js'
import { createRouter } from './lib/router.js'
import { registerRoutes } from './routes/index.js'

export function createAppServer() {
  const router = createRouter()
  registerRoutes(router)

  return http.createServer(async (req, res) => {
    if (req.method === 'OPTIONS') {
      sendNoContent(res)
      return
    }
    await router.handle(req, res)
  })
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  const server = createAppServer()
  server.listen(env.port, () => {
    console.log(`World Unification Game server running at http://localhost:${env.port}`)
  })
}
