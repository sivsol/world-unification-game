import {
  advanceOneDay,
  createNewGame,
  performDiplomacyAction,
  performNationalAction,
  resolvePendingEventChoice,
  resolvePlayerAttack,
  startConstruction,
  startResearch,
  updateBuildingWorkers,
  updateFormation,
  updateFormationType,
  updatePolicy,
} from '../../shared/gameEngine.js'
import { AI_EVENT_POOL, DIFFICULTIES, NATIONS } from '../../shared/gameData.js'
import { badRequest } from '../lib/errors.js'
import {
  createGameRecord,
  deleteGameRecord,
  listGameRecords,
  readGameRecord,
  toGameMeta,
  writeGameRecord,
} from '../repositories/gameRepository.js'
import { generateAiEventText } from './aiEventService.js'

// 这一层是“后端业务服务”：路由只负责收发 HTTP，这里负责读档、调用共享规则、再写回数据库。
export async function listGames() {
  return listGameRecords()
}

export async function createGame({ name, playerNationId = 'N01', difficultyId = 'standard' }) {
  // 新游戏只允许玩家选择 selectable 的国家；魔王城等势力由规则引擎自动运行。
  if (!NATIONS[playerNationId]?.selectable) throw badRequest('请选择一个可用国家。')
  if (!DIFFICULTIES[difficultyId]) throw badRequest('未知难度。')

  const state = createNewGame(playerNationId, difficultyId)
  const record = await createGameRecord({ name, playerNationId, difficultyId, state })
  return serializeGame(record)
}

export async function getGame(id) {
  return serializeGame(await readGameRecord(id))
}

export async function replaceGameState(id, state) {
  if (!state || typeof state !== 'object') throw badRequest('缺少游戏状态。')
  const record = await readGameRecord(id)
  record.state = state
  return serializeGame(await writeGameRecord(record))
}

export async function deleteGame(id) {
  await deleteGameRecord(id)
  return { deleted: true }
}

export async function advanceGameDays(id, { days = 1, autoResolvePending = false, choiceId = null } = {}) {
  return mutateGame(id, async (state) => {
    // 推进前记录已有 AI 事件 ID，推进后只给“新发生”的 AI 事件补文案。
    const previousAiEventIds = getAiAutoEventIds(state)
    const totalDays = Math.max(1, Math.min(30, Number(days || 1)))
    let next = state
    for (let i = 0; i < totalDays; i += 1) {
      // 如果存在待处理玩家事件，默认停止推进；这个保护避免跳过玩家选择。
      if (next.pendingEvent) {
        if (!autoResolvePending) break
        const selectedChoice = choiceId || next.pendingEvent.options?.[0]?.id
        next = resolvePendingEventChoice(next, selectedChoice)
      }
      next = advanceOneDay(next)
      if (next.pendingEvent && !autoResolvePending) break
    }
    // AI 文案失败不会影响游戏结算，generateAiEventText 内部会兜底。
    await enrichNewAiEventTexts(next, previousAiEventIds)
    return next
  })
}

export async function runBuildAction(id, { buildingId }) {
  if (!buildingId) throw badRequest('缺少建筑 ID。')
  return mutateGame(id, (state) => startConstruction(state, buildingId))
}

export async function runResearchAction(id, { techId }) {
  if (!techId) throw badRequest('缺少科技 ID。')
  return mutateGame(id, (state) => startResearch(state, techId))
}

export async function runWorkerAction(id, { buildingId, value }) {
  if (!buildingId) throw badRequest('缺少建筑 ID。')
  return mutateGame(id, (state) => updateBuildingWorkers(state, buildingId, value))
}

export async function runPolicyAction(id, { policyType, value }) {
  if (!policyType) throw badRequest('缺少政策类型。')
  return mutateGame(id, (state) => updatePolicy(state, policyType, value))
}

export async function runNationalAction(id, { actionId, targetNodeId = null }) {
  if (!actionId) throw badRequest('缺少国家行动 ID。')
  return mutateGame(id, (state) => performNationalAction(state, actionId, targetNodeId))
}

export async function runDiplomacyAction(id, { targetNationId, actionId }) {
  if (!targetNationId || !actionId) throw badRequest('缺少外交目标或行动 ID。')
  return mutateGame(id, (state) => performDiplomacyAction(state, targetNationId, actionId))
}

export async function runFormationAction(id, { path, value }) {
  if (!path) throw badRequest('缺少编队字段路径。')
  return mutateGame(id, (state) => updateFormation(state, path, value))
}

export async function runFormationTypeAction(id, { formationId }) {
  if (!formationId) throw badRequest('缺少阵型 ID。')
  return mutateGame(id, (state) => updateFormationType(state, formationId))
}

export async function runAttackAction(id, { targetNodeId, attackMode = 'declare' }) {
  if (!targetNodeId) throw badRequest('缺少目标城池。')
  return mutateGame(id, (state) => {
    const next = resolvePlayerAttack(state, targetNodeId, attackMode)
    if (next.pauseOnMajorEvent) next.paused = true
    return next
  })
}

export async function resolveGameEvent(id, eventId, { choiceId }) {
  return mutateGame(id, (state) => {
    if (!state.pendingEvent) throw badRequest('当前没有待处理事件。')
    if (eventId && state.pendingEvent.id !== eventId) throw badRequest('事件 ID 与当前待处理事件不一致。')
    const next = resolvePendingEventChoice(state, choiceId)
    // 处理完事件后自动继续游戏，除非该选择已经导致游戏结束。
    if (!next.gameOver) next.paused = false
    return next
  })
}

async function mutateGame(id, mutator) {
  // 所有写操作都走这个统一入口：读当前存档 -> 修改 state -> 写回 PostgreSQL -> 序列化返回。
  const record = await readGameRecord(id)
  record.state = await mutator(record.state)
  return serializeGame(await writeGameRecord(record))
}

function getAiAutoEventIds(state) {
  return new Set((state.eventHistory || []).filter((event) => event.choiceId === 'ai-auto').map((event) => event.id))
}

async function enrichNewAiEventTexts(state, previousAiEventIds) {
  // AI 国家事件先由本地规则结算数值，再并发生成“展示文案”；文案只影响日志文字，不改数值。
  const newEvents = (state.eventHistory || []).filter(
    (event) => event.choiceId === 'ai-auto' && !previousAiEventIds.has(event.id) && !event.aiTextProvider,
  )
  if (!newEvents.length) return

  const enrichedEvents = await Promise.all(
    [...newEvents].reverse().map(async (event) => {
      const seed = createAiEventSeed(state, event)
      const aiText = await generateAiEventText(seed)
      return { event, aiText }
    }),
  )

  for (const { event, aiText } of enrichedEvents) {
    applyAiTextToStateEvent(state, event, aiText)
  }
}

function createAiEventSeed(state, event) {
  // 传给大模型的上下文：只给它写文案所需的信息，同时明确禁止它改变规则结果。
  const nationConfig = NATIONS[event.nationId] || {}
  const nation = state.nations?.[event.nationId] || {}
  const node = event.nodeId ? state.nodes?.[event.nodeId] : null
  const eventConfig = AI_EVENT_POOL.find((item) => item.id === event.eventId || item.effect === event.effect)
  const playerNation = NATIONS[state.playerNationId] || {}
  const nationName = nationConfig.name || event.nationId || '未知势力'
  const localTitle = String(event.title || eventConfig?.name || '事件')
  const seedTitle = eventConfig?.name || localTitle.replace(`${nationName}：`, '')

  return {
    language: 'zh-CN',
    game: '那就战！世界统一模拟器',
    title: seedTitle,
    effect: event.effect,
    nationId: event.nationId,
    nationName,
    nodeName: node?.name || '',
    eventType: eventConfig?.type || event.type,
    worldRules: [
      'AI 只生成文案，不改变数值。',
      '事件影响已经由后端规则引擎结算。',
      '不得直接导致国家灭亡、城池易主、路线改变或战争宣告。',
      '事件应合理克制，不能大幅增强或削弱国家。',
    ],
    day: state.day,
    route: state.route || '未选择',
    playerNation: {
      id: state.playerNationId,
      name: playerNation.name,
      race: playerNation.race,
    },
    event: {
      id: event.eventId,
      effect: event.effect,
      localTitle: event.title,
      type: event.type,
      major: Boolean(event.major),
      localPublicText: event.text,
      localResultText: event.resultText,
      configName: eventConfig?.name || event.title,
      configType: eventConfig?.type || event.type,
    },
    nation: {
      id: event.nationId,
      name: nationName,
      race: nationConfig.race,
      personality: nationConfig.aiPersonality,
      traits: nationConfig.traits || [],
      resources: {
        population: nation.population || 0,
        food: nation.food || 0,
        gold: nation.gold || 0,
        wood: nation.wood || 0,
        stone: nation.stone || 0,
        ore: nation.ore || 0,
        knowledge: nation.knowledge || 0,
        faith: nation.faith || 0,
        army: nation.army || 0,
      },
      domestic: {
        stability: nation.stability || 0,
        happiness: nation.happiness || 0,
        diplomacy: nation.diplomacy || 0,
        morale: nation.morale || 0,
        warFatigue: nation.warFatigue || 0,
      },
    },
    node: node
      ? {
          id: node.id,
          name: node.name,
          role: node.role,
          terrain: node.terrain,
          defense: node.defense,
          alert: node.alert,
          development: node.development,
          special: node.special,
        }
      : null,
  }
}

function applyAiTextToStateEvent(state, event, aiText) {
  // 把 AI 文案同步到事件历史、最新情报和日志。这里不做任何资源/战争/外交数值变化。
  const nationName = NATIONS[event.nationId]?.name || '未知势力'
  const oldTitle = event.title
  const nextTitle = `${nationName}：${aiText.title}`
  const nextPublicText = aiText.publicText || event.text
  const nextResultText = aiText.resultText || event.resultText

  event.title = nextTitle
  event.description = aiText.description || event.description
  event.text = nextPublicText
  event.resultText = nextResultText
  event.aiTextProvider = aiText.provider || 'unknown'
  event.aiTextReason = aiText.reason || null

  const latestIntel = state.aiIntel?.[event.nationId]
  if (latestIntel?.id === event.id) {
    latestIntel.title = nextTitle
    latestIntel.description = event.description
    latestIntel.text = nextPublicText
    latestIntel.resultText = nextResultText
    latestIntel.aiTextProvider = event.aiTextProvider
    latestIntel.aiTextReason = event.aiTextReason
  }

  const log = (state.logs || []).find(
    (item) => item.day === event.day && item.title === oldTitle && ['intel', 'world'].includes(item.type),
  )
  if (log) {
    log.title = nextTitle
    log.text = nextPublicText
    log.aiTextProvider = event.aiTextProvider
    log.aiTextReason = event.aiTextReason
  }
}

function serializeGame(record) {
  return {
    ...toGameMeta(record),
    state: record.state,
  }
}
