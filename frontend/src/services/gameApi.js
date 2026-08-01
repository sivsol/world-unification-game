const ACTIVE_GAME_ID_KEY = 'world-unification-game-active-server-game-id'

// 前端 API 客户端保持很薄：只负责请求后端，所有游戏规则和存档写入都由后端处理。
async function requestJson(path, options = {}) {
  const response = await fetch(path, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers || {}),
    },
  })

  const payload = await response.json().catch(() => ({}))
  if (!response.ok || payload.ok === false) {
    const message = payload.error?.message || `后端请求失败：${response.status}`
    throw new Error(message)
  }
  return payload
}

function post(path, body = {}) {
  return requestJson(path, {
    method: 'POST',
    body: JSON.stringify(body),
  })
}

export function getActiveGameId() {
  // localStorage 只保存“当前选中的后端存档 ID”，真正的游戏状态保存在 PostgreSQL。
  return window.localStorage?.getItem(ACTIVE_GAME_ID_KEY) || ''
}

export function setActiveGameId(gameId) {
  if (!gameId) {
    window.localStorage?.removeItem(ACTIVE_GAME_ID_KEY)
    return
  }
  window.localStorage?.setItem(ACTIVE_GAME_ID_KEY, gameId)
}

export async function listGames() {
  const payload = await requestJson('/api/games')
  return payload.games || []
}

export async function createGame({ playerNationId, difficultyId, name }) {
  const payload = await post('/api/games', { playerNationId, difficultyId, name })
  return payload.game
}

export async function getGame(gameId) {
  const payload = await requestJson(`/api/games/${gameId}`)
  return payload.game
}

export async function replaceGameState(gameId, state) {
  const payload = await requestJson(`/api/games/${gameId}`, {
    method: 'PUT',
    body: JSON.stringify({ state }),
  })
  return payload.game
}

export async function deleteGame(gameId) {
  await requestJson(`/api/games/${gameId}`, { method: 'DELETE' })
}

export async function advanceDays(gameId, days = 1) {
  const payload = await post(`/api/games/${gameId}/advance-day`, { days })
  return payload.game
}

export async function build(gameId, buildingId) {
  const payload = await post(`/api/games/${gameId}/actions/build`, { buildingId })
  return payload.game
}

export async function research(gameId, techId) {
  const payload = await post(`/api/games/${gameId}/actions/research`, { techId })
  return payload.game
}

export async function updateWorkers(gameId, { buildingId, value }) {
  const payload = await post(`/api/games/${gameId}/actions/update-workers`, { buildingId, value })
  return payload.game
}

export async function updatePolicy(gameId, { type, value }) {
  const payload = await post(`/api/games/${gameId}/actions/update-policy`, { policyType: type, value })
  return payload.game
}

export async function updateFormation(gameId, { path, value }) {
  const payload = await post(`/api/games/${gameId}/actions/formation`, { path, value })
  return payload.game
}

export async function updateFormationType(gameId, formationId) {
  const payload = await post(`/api/games/${gameId}/actions/formation-type`, { formationId })
  return payload.game
}

export async function nationalAction(gameId, { actionId, targetNodeId = null }) {
  const payload = await post(`/api/games/${gameId}/actions/national`, { actionId, targetNodeId })
  return payload.game
}

export async function diplomacyAction(gameId, { targetNationId, actionId }) {
  const payload = await post(`/api/games/${gameId}/actions/diplomacy`, { targetNationId, actionId })
  return payload.game
}

export async function attack(gameId, { targetNodeId, attackMode }) {
  const payload = await post(`/api/games/${gameId}/actions/attack`, { targetNodeId, attackMode })
  return payload.game
}

export async function resolveEvent(gameId, eventId, choiceId) {
  const payload = await post(`/api/games/${gameId}/events/${eventId}/resolve`, { choiceId })
  return payload.game
}
