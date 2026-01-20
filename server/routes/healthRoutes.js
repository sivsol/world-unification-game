export function registerHealthRoutes(router) {
  router.get(/^\/api\/health$/, async () => ({
    body: {
      status: 'ok',
      service: 'world-unification-game-server',
      time: new Date().toISOString(),
    },
  }))
}
