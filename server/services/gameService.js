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
import { DIFFICULTIES, NATIONS } from '../../shared/gameData.js'
import { badRequest } from '../lib/errors.js'
import {
  createGameRecord,
  deleteGameRecord,
  listGameRecords,
  readGameRecord,
  toGameMeta,
  writeGameRecord,
} from '../repositories/gameRepository.js'

export async function listGames() {
  return listGameRecords()
}

export async function createGame({ name, playerNationId = 'N01', difficultyId = 'standard' }) {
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
  return mutateGame(id, (state) => {
    const totalDays = Math.max(1, Math.min(30, Number(days || 1)))
    let next = state
    for (let i = 0; i < totalDays; i += 1) {
      if (next.pendingEvent) {
        if (!autoResolvePending) break
        const selectedChoice = choiceId || next.pendingEvent.options?.[0]?.id
        next = resolvePendingEventChoice(next, selectedChoice)
      }
      next = advanceOneDay(next)
      if (next.pendingEvent && !autoResolvePending) break
    }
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
    return resolvePendingEventChoice(state, choiceId)
  })
}

async function mutateGame(id, mutator) {
  const record = await readGameRecord(id)
  record.state = mutator(record.state)
  return serializeGame(await writeGameRecord(record))
}

function serializeGame(record) {
  return {
    ...toGameMeta(record),
    state: record.state,
  }
}
