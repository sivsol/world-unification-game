import { generateAiEventText, getAiEventStatus, testAiEventConnection } from '../services/aiEventService.js'

export function registerAiRoutes(router) {
  router.get(/^\/api\/ai-events\/status$/, async () => ({
    body: {
      status: getAiEventStatus(),
    },
  }))

  router.post(/^\/api\/ai-events\/test$/, async () => ({
    body: {
      status: await testAiEventConnection(),
    },
  }))

  router.post(/^\/api\/ai-events\/generate-text$/, async ({ body }) => ({
    body: {
      eventText: await generateAiEventText(body),
    },
  }))
}
