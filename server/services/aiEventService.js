import { env } from '../config/env.js'
import { badRequest } from '../lib/errors.js'
import { postJsonToOpenAi } from './openAiHttpClient.js'

// AI 必须返回这四个字段。注意：AI 只负责展示文本，游戏数值已经由本地规则结算。
const EVENT_TEXT_SCHEMA = {
  type: 'object',
  additionalProperties: false,
  required: ['title', 'description', 'publicText', 'resultText'],
  properties: {
    title: { type: 'string' },
    description: { type: 'string' },
    publicText: { type: 'string' },
    resultText: { type: 'string' },
  },
}

export async function generateAiEventText(seed = {}) {
  if (!seed || typeof seed !== 'object') throw badRequest('缺少事件上下文。')

  // 本地兜底永远先准备好：没配 Key、接口报错、模型返回异常时都不会阻塞游戏运行。
  const fallback = createFallbackEventText(seed)
  if (!env.aiEventTextEnabled) {
    return {
      provider: 'local-fallback',
      reason: 'AI_EVENT_TEXT_ENABLED=false，已使用本地兜底文案。',
      ...fallback,
    }
  }

  if (!isOpenAiConfigured()) {
    return {
      provider: 'local-fallback',
      reason: `未配置 ${env.aiEventApiKeyEnv} 或 OPENAI_MODEL，已使用本地兜底文案。`,
      ...fallback,
    }
  }

  try {
    return {
      provider: env.aiEventProvider,
      ...(await requestOpenAiEventText(seed, fallback)),
    }
  } catch (error) {
    return {
      provider: 'local-fallback',
      reason: `AI 文案生成失败，已使用本地兜底：${error.message}`,
      ...fallback,
    }
  }
}

export function getAiEventStatus() {
  // 给命令行测试和后端诊断用；前端玩家界面不展示这类开发信息。
  const hasApiKey = Boolean(env.openaiApiKey)
  const hasModel = Boolean(env.openaiModel)
  const configured = env.aiEventTextEnabled && hasModel && (!env.aiEventRequiresApiKey || hasApiKey)

  return {
    enabled: env.aiEventTextEnabled,
    configured,
    hasApiKey,
    hasModel,
    providerName: env.aiEventProvider,
    apiMode: env.aiEventApiMode,
    apiKeyEnv: env.aiEventApiKeyEnv,
    requiresApiKey: env.aiEventRequiresApiKey,
    model: env.openaiModel || '',
    timeoutMs: env.aiEventTextTimeoutMs,
    testTimeoutMs: env.aiEventTestTimeoutMs,
    provider: configured ? env.aiEventProvider : 'local-fallback',
    endpoint: getAiEndpoint(),
    proxyEnabled: Boolean(env.openaiProxyUrl),
  }
}

export async function testAiEventConnection() {
  // 这个测试会真的请求一次模型接口，用于确认 Key、代理、模型名、Base URL 是否都可用。
  const status = getAiEventStatus()
  if (!status.enabled) {
    return {
      ...status,
      connected: false,
      message: 'AI_EVENT_TEXT_ENABLED=false，当前不会调用 OpenAI。',
    }
  }
  if (env.aiEventRequiresApiKey && !status.hasApiKey) {
    return {
      ...status,
      connected: false,
      message: `未配置 ${env.aiEventApiKeyEnv}，当前不会调用 AI 接口。`,
    }
  }
  if (!status.hasModel) {
    return {
      ...status,
      connected: false,
      message: '未配置 OPENAI_MODEL，当前不会调用 OpenAI。',
    }
  }

  const startedAt = Date.now()
  const fallback = createFallbackEventText({
    nationName: '魔王城',
    effect: 'demonMuster',
    nodeName: '魔王城',
  })

  try {
    const eventText = await requestOpenAiEventText(
      {
        language: 'zh-CN',
        game: '那就战！世界统一模拟器',
        title: 'AI 接口连通测试',
        effect: 'demonMuster',
        nationName: '魔王城',
        nodeName: '魔王城',
        worldRules: ['这是一次连接测试，只需要返回事件文案，不改变任何游戏状态。'],
      },
      fallback,
      { timeoutMs: env.aiEventTestTimeoutMs, maxOutputTokens: 240 },
    )
    return {
      ...status,
      connected: true,
      latencyMs: Date.now() - startedAt,
      message: `${env.aiEventProvider} 接口连接成功，事件文案会优先使用 AI 生成。`,
      eventText,
    }
  } catch (error) {
    return {
      ...status,
      connected: false,
      latencyMs: Date.now() - startedAt,
      message: `${env.aiEventProvider} 接口连接失败：${error.message}`,
    }
  }
}

function isOpenAiConfigured() {
  return env.aiEventTextEnabled && Boolean(env.openaiModel) && (!env.aiEventRequiresApiKey || Boolean(env.openaiApiKey))
}

async function requestOpenAiEventText(seed, fallback, options = {}) {
  // 这里同时兼容两类接口：
  // - OpenAI Responses API: /responses
  // - OpenAI 兼容 Chat Completions: /chat/completions，例如 DashScope 千问
  const timeoutMs = options.timeoutMs || env.aiEventTextTimeoutMs
  const maxOutputTokens = options.maxOutputTokens || 420
  try {
    const response = await postJsonToOpenAi(getAiEndpoint(), {
      timeoutMs,
      proxyUrl: env.openaiProxyUrl,
      headers: createAiRequestHeaders(),
      body: createAiRequestBody(seed, maxOutputTokens),
    })

    if (!response.ok) throw new Error(await readOpenAiError(response))
    const payload = await response.json()
    const text = extractOutputText(payload)
    if (!text) throw new Error('AI 返回内容为空。')
    const parsed = parseEventTextJson(text)
    return sanitizeEventText(parsed, fallback)
  } catch (error) {
    if (['AbortError', 'TimeoutError'].includes(error.name)) throw new Error(`请求超过 ${timeoutMs}ms，已超时。`)
    throw new Error(formatOpenAiClientError(error))
  }
}

function createAiRequestHeaders() {
  const headers = { 'Content-Type': 'application/json' }
  if (env.openaiApiKey) headers.Authorization = `Bearer ${env.openaiApiKey}`
  return headers
}

function getAiEndpoint() {
  // Base URL 不包含最后的接口路径，具体路径由 apiMode 决定。
  if (env.aiEventProvider === 'ollama') return `${env.openaiBaseUrl.replace(/\/v1$/i, '')}/api/chat`
  return `${env.openaiBaseUrl}/${env.aiEventApiMode === 'chat' ? 'chat/completions' : 'responses'}`
}

function createAiRequestBody(seed, maxOutputTokens) {
  // 为了让不同模型都稳定返回 JSON，Chat 模式除了 response_format，也在提示词中重复约束输出格式。
  const systemPrompt =
    '你是幻想策略游戏的事件文案生成器。只生成合理、克制、符合世界观的事件文本；不得改变数值；不得直接导致国家灭亡、城市易主或路线强制改变。'
  const userPrompt = [
    ...(env.aiEventProvider === 'ollama' ? ['/no_think'] : []),
    '请根据下面的事件上下文生成中文事件文案。',
    '边界：AI 只负责文案，不负责数值；不要新增任何实际效果；不要让国家直接灭亡、城池直接易主或路线强制改变。',
    '风格：符合国家种族、AI 性格、当前世界路线和事件类型；描述要克制可信，像策略游戏事件日志。',
    '必须只输出一个 JSON 对象，不要输出 Markdown，不要输出额外解释。',
    'JSON 字段必须为：title, description, publicText, resultText。',
    '字段要求：title 是 2-12 个汉字的事件名，不要复述规则；description 是具体情报描述；publicText 是玩家能看到的公开消息；resultText 是简短结算结果。',
    '示例 title：粮仓调度、边境戒严、深渊整编、古林仪式。',
    JSON.stringify(seed),
  ].join('\n')

  if (env.aiEventProvider === 'ollama') {
    return {
      model: env.openaiModel,
      stream: false,
      think: false,
      format: 'json',
      messages: [
        { role: 'system', content: systemPrompt },
        { role: 'user', content: userPrompt },
      ],
      options: {
        num_predict: maxOutputTokens,
        temperature: 0.35,
      },
    }
  }

  if (env.aiEventApiMode === 'chat') {
    const body = {
      model: env.openaiModel,
      messages: [
        { role: 'system', content: systemPrompt },
        { role: 'user', content: userPrompt },
      ],
      response_format: { type: 'json_object' },
      max_tokens: maxOutputTokens,
    }
    if (env.aiEventProvider === 'ollama') body.think = false
    return body
  }

  return {
    model: env.openaiModel,
    max_output_tokens: maxOutputTokens,
    store: false,
    input: [
      { role: 'system', content: systemPrompt },
      { role: 'user', content: userPrompt },
    ],
    text: {
      format: {
        type: 'json_schema',
        name: 'game_event_text',
        strict: true,
        schema: EVENT_TEXT_SCHEMA,
      },
    },
  }
}

function formatOpenAiClientError(error) {
  // Node 的 fetch/代理错误经常只有 “fetch failed”，这里尽量翻译成能操作的提示。
  const causeCode = error.cause?.code
  const causeMessage = error.cause?.message
  if (causeCode === 'UND_ERR_CONNECT_TIMEOUT') {
    return `命令行无法连接 OpenAI 接口（${causeCode}）。这通常是网络、代理或防火墙问题；如果浏览器能访问 OpenAI，请确认后端 Node 进程也走了同一个代理。`
  }
  if (causeCode) return `${error.message}（${causeCode}：${causeMessage || '无详细信息'}）`
  return error.message || 'AI 请求失败。'
}

async function readOpenAiError(response) {
  const payload = await response.json().catch(() => null)
  const message = payload?.error?.message || response.statusText || '请求失败'
  return `AI API ${response.status}：${message}`
}

function extractOutputText(payload) {
  // Responses API 和 Chat Completions 的返回结构不同，这里统一抽出模型文本。
  if (typeof payload.output_text === 'string') return payload.output_text
  if (typeof payload.message?.content === 'string') return payload.message.content
  const chatText = payload.choices?.[0]?.message?.content
  if (typeof chatText === 'string') return chatText
  const chunks = []
  for (const item of payload.output || []) {
    for (const content of item.content || []) {
      if (content.type === 'output_text' && content.text) chunks.push(content.text)
    }
  }
  return chunks.join('')
}

function parseEventTextJson(text) {
  // 部分兼容模型会把 JSON 包在 ```json 代码块里；这里做一次温和清洗。
  const trimmed = String(text || '').trim()
  const withoutFence = trimmed.replace(/^```(?:json)?\s*/i, '').replace(/\s*```$/i, '')
  try {
    return JSON.parse(withoutFence)
  } catch {
    const start = withoutFence.indexOf('{')
    const end = withoutFence.lastIndexOf('}')
    if (start >= 0 && end > start) return JSON.parse(withoutFence.slice(start, end + 1))
    throw new Error('AI 返回内容不是合法 JSON。')
  }
}

function sanitizeEventText(value, fallback) {
  return {
    title: trimText(value.title, fallback.title, 28),
    description: trimText(value.description, fallback.description, 220),
    publicText: trimText(value.publicText, fallback.publicText, 120),
    resultText: trimText(value.resultText, fallback.resultText, 120),
  }
}

function trimText(value, fallback, maxLength) {
  const text = String(value || fallback || '').replace(/\s+/g, ' ').trim()
  return text.length > maxLength ? `${text.slice(0, maxLength)}…` : text
}

function createFallbackEventText(seed) {
  // 无 AI 或 AI 失败时的本地文案库。它要足够具体，避免事件又退回“地方异动”。
  const nation = seed.nation || {}
  const event = seed.event || {}
  const node = seed.node || {}
  const nationName = seed.nationName || nation.name || seed.nationId || nation.id || '未知势力'
  const effect = seed.effect || event.effect || 'unknown'
  const nodeName = seed.nodeName || node.name || '核心地区'
  const title = seed.title || event.configName || event.localTitle || '边境传闻'
  const detailMap = {
    aiGranaryRelief: {
      title: '粮仓紧急调度',
      description: `${nationName}的粮食储备承压，执政者临时抽调国库资金，在${nodeName}补充粮仓并安抚民众。`,
      publicText: `${nationName}开始调拨粮仓，短期饥荒风险有所下降。`,
      resultText: '粮食得到补充，但国库被消耗，稳定和民心小幅回升。',
    },
    aiCivilUnrest: {
      title: '地方议事厅骚动',
      description: `${nationName}的低稳定地区出现抗议与逃散，${nodeName}的守备被迫介入维持秩序。`,
      publicText: `${nationName}内部出现骚动，地方秩序受到冲击。`,
      resultText: '金币和人口出现损失，稳定与幸福下降，战争疲劳增加。',
    },
    aiBorderLockdown: {
      title: '边境戒严令',
      description: `${nationName}在${nodeName}发布戒严令，巡逻队封锁道路，城防工匠加固哨塔。`,
      publicText: `${nationName}加强了${nodeName}的边境戒备。`,
      resultText: '消耗金币后，目标城池警戒与防御提高，民众压力略增。',
    },
    aiTradeBoom: {
      title: '跨境商路繁荣',
      description: `${nationName}的商队重新活跃，货车与粮袋沿道路进入${nodeName}，市场税收明显增加。`,
      publicText: `${nationName}近期贸易活跃，国库收入有所增加。`,
      resultText: '金币和粮食增加，外交影响力略微提高。',
    },
    aiRecruitmentDrive: {
      title: '征兵名册扩编',
      description: `${nationName}开始扩充征兵名册，年轻人被编入训练营，粮仓也随军需调拨而减少。`,
      publicText: `${nationName}正在扩充军队，边境军力有所增长。`,
      resultText: '军队人数增加并消耗粮食，士气提高，民心略受影响。',
    },
    aiScholarCouncil: {
      title: '学者议会开幕',
      description: `${nationName}召集学者、工匠与术士讨论发展路线，部分国库资金被投入研究机构。`,
      publicText: `${nationName}的研究机构近期较为活跃。`,
      resultText: '消耗金币后获得知识，正在进行的研究可能被推进。',
    },
    humanTradeCharter: {
      title: '王都商约',
      description: `${nationName}由王都牵头修订商约，贵族与商会获得新的贸易许可，粮食与金币流入国库。`,
      publicText: `${nationName}通过新商约扩大了贸易收益。`,
      resultText: '金币、粮食与外交影响力提高。',
    },
    elfForestRite: {
      title: '古林仪式',
      description: `${nationName}在古林深处举行仪式，精灵贤者引导魔力回流，林地警戒也随之提高。`,
      publicText: `${nationName}的森林仪式增强了奥术储备。`,
      resultText: '知识与魔晶增加，幸福小幅提升，节点警戒略有提高。',
    },
    beastClanMigration: {
      title: '部族迁徙',
      description: `${nationName}接纳新的游牧部族，帐篷与兽栏在城外铺开，人口和兵源同步增长。`,
      publicText: `${nationName}有新的部族加入，人口与兵源有所增长。`,
      resultText: '人口与军队增加，但粮食被消耗，稳定略受迁徙压力影响。',
    },
    dwarfRuneForge: {
      title: '符文锻炉',
      description: `${nationName}点燃符文锻炉，矿物被送入深炉，武器和护甲在锻锤声中出库。`,
      publicText: `${nationName}的军工产出增强，装备储备上升。`,
      resultText: '消耗矿物后获得武器与护甲，士气提高。',
    },
    holyPilgrimage: {
      title: '圣谕巡礼',
      description: `${nationName}组织巡礼队带着圣徽穿越各城，信徒捐献让圣库与宗教影响同步扩大。`,
      publicText: `${nationName}的朝圣活动扩大了宗教影响。`,
      resultText: '信仰与金币增加，稳定和外交影响力提高。',
    },
    demonMuster: {
      title: '深渊军团整编',
      description: `${nationName}的黑铁城门后传来战鼓，恶魔军团重新编队，矿物被铸成更适合远征的军备。`,
      publicText: '魔王城深处传出战鼓，恶魔军团规模继续扩大。',
      resultText: '军队和驻军增加，矿物被消耗，士气提高。',
    },
    demonMiasma: {
      title: '魔瘴外溢',
      description: `${nationName}周边的魔瘴越过焦黑荒地，斥候报告邻近城池的守军已经提高警戒。`,
      publicText: '魔王城外的魔瘴变浓，邻近国家纷纷提高警戒。',
      resultText: '魔王城军队与知识增加，邻近城池警戒上升，周边士气受压。',
    },
  }
  const detail = detailMap[effect]
  if (detail) return detail

  return {
    title,
    description: `${nationName}在${nodeName}出现新的局势变化。地方官员已经开始处理，影响被控制在可承受范围内。`,
    publicText: `${nationName}传出“${title}”的消息。`,
    resultText: `${title}已经按本地规则结算，具体数值已同步到国家状态。`,
  }
}
