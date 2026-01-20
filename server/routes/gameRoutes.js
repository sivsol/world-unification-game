import {
  advanceGameDays,
  createGame,
  deleteGame,
  getGame,
  listGames,
  replaceGameState,
  resolveGameEvent,
  runAttackAction,
  runBuildAction,
  runDiplomacyAction,
  runFormationAction,
  runFormationTypeAction,
  runNationalAction,
  runPolicyAction,
  runResearchAction,
  runWorkerAction,
} from '../services/gameService.js'

const gameIdPattern = '(?<id>[a-zA-Z0-9_-]+)'

export function registerGameRoutes(router) {
  router.get(/^\/api\/games$/, async () => ({
    body: { games: await listGames() },
  }))

  router.post(/^\/api\/games$/, async ({ body }) => ({
    status: 201,
    body: { game: await createGame(body) },
  }))

  router.get(new RegExp(`^/api/games/${gameIdPattern}$`), async ({ params }) => ({
    body: { game: await getGame(params.id) },
  }))

  router.put(new RegExp(`^/api/games/${gameIdPattern}$`), async ({ params, body }) => ({
    body: { game: await replaceGameState(params.id, body.state || body) },
  }))

  router.delete(new RegExp(`^/api/games/${gameIdPattern}$`), async ({ params }) => ({
    body: await deleteGame(params.id),
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/advance-day$`), async ({ params, body }) => ({
    body: { game: await advanceGameDays(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/build$`), async ({ params, body }) => ({
    body: { game: await runBuildAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/research$`), async ({ params, body }) => ({
    body: { game: await runResearchAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/update-workers$`), async ({ params, body }) => ({
    body: { game: await runWorkerAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/update-policy$`), async ({ params, body }) => ({
    body: { game: await runPolicyAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/national$`), async ({ params, body }) => ({
    body: { game: await runNationalAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/diplomacy$`), async ({ params, body }) => ({
    body: { game: await runDiplomacyAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/formation$`), async ({ params, body }) => ({
    body: { game: await runFormationAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/formation-type$`), async ({ params, body }) => ({
    body: { game: await runFormationTypeAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/actions/attack$`), async ({ params, body }) => ({
    body: { game: await runAttackAction(params.id, body) },
  }))

  router.post(new RegExp(`^/api/games/${gameIdPattern}/events/(?<eventId>[a-zA-Z0-9_-]+)/resolve$`), async ({ params, body }) => ({
    body: { game: await resolveGameEvent(params.id, params.eventId, body) },
  }))
}
