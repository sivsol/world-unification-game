import { checkDatabaseConnection } from '../db/postgres.js'

export function registerHealthRoutes(router) {
  router.get(/^\/api\/health$/, async () => {
    const body = {
      status: 'ok',
      service: 'world-unification-game-server',
      time: new Date().toISOString(),
      database: {
        status: 'connected',
        time: null,
      },
    }

    try {
      body.database.time = await checkDatabaseConnection()
    } catch (error) {
      body.database.status = 'disconnected'
      body.database.error = error.message
    }

    return { body }
  })
}
