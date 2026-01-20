import { generateAiEventText } from '../services/aiEventService.js'

export function registerAiRoutes(router) {
  router.post(/^\/api\/ai-events\/generate-text$/, async ({ body }) => ({
    body: {
      eventText: await generateAiEventText(body),
    },
  }))
}
