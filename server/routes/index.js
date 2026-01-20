import { registerAiRoutes } from './aiRoutes.js'
import { registerGameRoutes } from './gameRoutes.js'
import { registerHealthRoutes } from './healthRoutes.js'

export function registerRoutes(router) {
  registerHealthRoutes(router)
  registerGameRoutes(router)
  registerAiRoutes(router)
}
