import { testAiEventConnection } from '../services/aiEventService.js'

const result = await testAiEventConnection()

console.log(JSON.stringify(result, null, 2))
process.exit(result.connected ? 0 : 1)
