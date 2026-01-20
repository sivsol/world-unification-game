import { env } from '../config/env.js'
import { badRequest } from '../lib/errors.js'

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

  const fallback = createFallbackEventText(seed)
  if (!env.openaiApiKey || !env.openaiModel) {
    return {
      provider: 'local-fallback',
      reason: '未配置 OPENAI_API_KEY 或 OPENAI_MODEL，已使用本地兜底文案。',
      ...fallback,
    }
  }

  try {
    const response = await fetch('https://api.openai.com/v1/responses', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${env.openaiApiKey}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        model: env.openaiModel,
        input: [
          {
            role: 'system',
            content:
              '你是幻想策略游戏的事件文案生成器。只生成合理、克制、符合世界观的事件文本；不得改变数值；不得直接导致国家灭亡、城市易主或路线强制改变。',
          },
          {
            role: 'user',
            content: JSON.stringify(seed),
          },
        ],
        text: {
          format: {
            type: 'json_schema',
            name: 'game_event_text',
            strict: true,
            schema: EVENT_TEXT_SCHEMA,
          },
        },
      }),
    })

    if (!response.ok) throw new Error(`OpenAI API ${response.status}`)
    const payload = await response.json()
    const text = extractOutputText(payload)
    const parsed = JSON.parse(text)
    return {
      provider: 'openai',
      ...sanitizeEventText(parsed, fallback),
    }
  } catch (error) {
    return {
      provider: 'local-fallback',
      reason: `AI 文案生成失败，已使用本地兜底：${error.message}`,
      ...fallback,
    }
  }
}

function extractOutputText(payload) {
  if (typeof payload.output_text === 'string') return payload.output_text
  const chunks = []
  for (const item of payload.output || []) {
    for (const content of item.content || []) {
      if (content.type === 'output_text' && content.text) chunks.push(content.text)
    }
  }
  return chunks.join('')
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
  const nationName = seed.nationName || seed.nationId || '某个国家'
  const effect = seed.effect || 'unknown'
  const titleMap = {
    demonMuster: '深渊军团整编',
    demonMiasma: '魔瘴外溢',
    holyPilgrimage: '圣谕巡礼',
    dwarfRuneForge: '符文锻炉',
    beastClanMigration: '部族迁徙',
    elfForestRite: '古林仪式',
    humanTradeCharter: '王都商约',
  }
  const title = seed.title || titleMap[effect] || '地方异动'
  return {
    title,
    description: `${nationName}发生了新的国内动向。地方官员已经开始处理，影响会控制在可承受范围内。`,
    publicText: `${nationName}传出${title}的消息。`,
    resultText: `${title}已经结算，具体数值由本地规则引擎控制。`,
  }
}
