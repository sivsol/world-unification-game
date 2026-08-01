import {
  AI_EVENT_POOL,
  BUILDINGS,
  DIFFICULTIES,
  DIPLOMACY_ACTIONS,
  EQUIPMENT,
  EVENT_POOL,
  FORMATIONS,
  GAME_RULES,
  MAP_EDGES,
  MAP_NODES,
  NATIONAL_ACTIONS,
  NATIONS,
  SPECIAL_LINKS,
  TAX_POLICIES,
  TECHNOLOGIES,
  UNITS,
} from '../data/gameData.js'

const BUILDING_WORKER_CAPACITY_PER_LEVEL = 500
const BASE_USABLE_LAND_RATIO = 0.04
const MIN_STARTING_USABLE_LAND = 18
const BASE_BUILDING_LEVEL_CAP = 1
const PLAYER_INITIAL_EVENT_COOLDOWN = [2, 4]
const AI_INITIAL_EVENT_COOLDOWN = [3, 6]
const PLAYER_MINOR_EVENT_COOLDOWN = [2, 5]
const PLAYER_MAJOR_EVENT_COOLDOWN = [5, 10]
const AI_EVENT_MISS_COOLDOWN = [1, 3]
const AI_EVENT_EMPTY_COOLDOWN = [2, 5]
const AI_GLOBAL_EVENT_COOLDOWN_PEACE = [1, 2]
const AI_GLOBAL_EVENT_COOLDOWN_ACTIVE_ROUTE = [1, 2]
const SCALABLE_STARTING_RESOURCES = new Set([
  'food',
  'gold',
  'wood',
  'stone',
  'ore',
  'faith',
  'knowledge',
  'weapons',
  'armor',
  'magicCrystal',
  'beastResource',
  'runeAlloy',
])

const STARTING_BUILDINGS = {
}

const STARTING_WORKERS = {
}

// 本文件是前端展示计算引擎。前端只用它做显示判断（如建筑等级上限、资源增长预览），
// 真正会改存档的规则结算由 Java 后端（server-java）调用。
export function clamp(value, min, max) {
  return Math.min(max, Math.max(min, value))
}

export function formatNumber(value) {
  return Math.round(Number(value || 0)).toLocaleString('zh-CN')
}

function cloneGameState(state) {
  return JSON.parse(JSON.stringify(state))
}

export function createNewGame(playerNationId, difficultyId = 'standard') {
  // 创建完整初始状态：国家、地图节点、外交关系、事件冷却、玩家默认编队都在这里初始化。
  const difficulty = DIFFICULTIES[difficultyId] || DIFFICULTIES.standard
  const nations = Object.fromEntries(
    Object.values(NATIONS).map((nation) => {
      const isPlayer = nation.id === playerNationId
      const isDemon = nation.id === 'M01'
      const resourceFactor = isPlayer ? difficulty.playerResources : 1
      const starting = scaleStarting(nation.starting, resourceFactor)
      const buildings = createStartingBuildings(nation.id)
      const buildingWorkers = createStartingWorkers(nation.id, buildings, starting)

      return [
        nation.id,
        {
          id: nation.id,
          alive: true,
          isPlayer,
          atWarWith: [],
          allies: [],
          relations: {},
          route: null,
          taxPolicy: 'standard',
          buildings,
          buildingWorkers,
          technologies: [],
          constructionQueue: [],
          currentResearch: null,
          actionCooldowns: {},
          blessingDays: 0,
          tradeFocus: [],
          embargoes: [],
          lastEventDay: 0,
          eventCooldown: isPlayer ? randomInt(...PLAYER_INITIAL_EVENT_COOLDOWN) : randomInt(...AI_INITIAL_EVENT_COOLDOWN),
          ...starting,
          growthFactor: isPlayer
            ? difficulty.playerGrowth
            : isDemon
              ? difficulty.demonGrowth
              : difficulty.aiGrowth,
        },
      ]
    }),
  )

  const nodes = Object.fromEntries(
    MAP_NODES.map((node) => [
      node.id,
      {
        ...node,
        ownerId: node.nationId,
        originalOwnerId: node.nationId,
        besieged: false,
        damaged: 0,
      },
    ]),
  )

  const state = {
    version: 1,
    day: 1,
    speed: GAME_RULES.defaultSpeed,
    paused: true,
    pauseOnMajorEvent: GAME_RULES.defaultPauseOnMajorEvent,
    difficultyId,
    playerNationId,
    route: null,
    selectedNodeId: NATIONS[playerNationId].capitalId,
    selectedTargetId: null,
    formation: createDefaultFormation(playerNationId),
    nations,
    nodes,
    pendingEvent: null,
    eventHistory: [],
    aiIntel: {},
    lastAiEventDay: 0,
    aiEventCooldown: randomInt(...AI_GLOBAL_EVENT_COOLDOWN_PEACE),
    logs: [
      {
        id: cryptoId(),
        day: 1,
        type: 'system',
        title: '开局',
        text: `你选择了${NATIONS[playerNationId].name}。世界仍处在短暂的和平里，但魔王城的阴影已经压在边境。`,
        major: true,
      },
    ],
    lastAutoSaveAt: Date.now(),
    gameOver: null,
  }

  for (const nation of Object.values(state.nations)) {
    for (const other of Object.values(state.nations)) {
      if (nation.id === other.id) continue
      nation.relations[other.id] = other.id === 'M01' || nation.id === 'M01' ? -80 : getInitialRelation(nation.id, other.id)
    }
  }

  return state
}

function getInitialRelation(a, b) {
  const pair = [a, b].sort().join('-')
  const table = {
    'N01-N02': 45,
    'N01-N03': 55,
    'N01-N04': 50,
    'N01-N05': 60,
    'N02-N03': 35,
    'N02-N04': 40,
    'N02-N05': 45,
    'N03-N04': 38,
    'N03-N05': 55,
    'N04-N05': 50,
  }
  return table[pair] ?? 45
}

function scaleStarting(starting, factor) {
  return Object.fromEntries(
    Object.entries(starting).map(([key, value]) => [
      key,
      typeof value === 'number' && SCALABLE_STARTING_RESOURCES.has(key) ? Math.round(value * factor) : value,
    ]),
  )
}

function createStartingBuildings(nationId) {
  return {
    ...Object.fromEntries(Object.keys(BUILDINGS).map((id) => [id, 0])),
    ...(STARTING_BUILDINGS[nationId] || {}),
  }
}

function createStartingWorkers(nationId, buildings, starting) {
  const workerMap = Object.fromEntries(Object.keys(BUILDINGS).map((id) => [id, 0]))
  const preferred = STARTING_WORKERS[nationId] || {}
  let available = Math.max(0, Number(starting.population || 0) - Number(starting.army || 0))

  for (const [buildingId, targetWorkers] of Object.entries(preferred)) {
    const capacity = getBuildingCapacityFromLevel(buildings[buildingId])
    const assigned = clamp(Math.round(Number(targetWorkers || 0)), 0, Math.min(capacity, available))
    workerMap[buildingId] = assigned
    available -= assigned
  }

  return workerMap
}

function getBuildingCapacityFromLevel(level) {
  return Math.max(0, Number(level || 0)) * BUILDING_WORKER_CAPACITY_PER_LEVEL
}

export function createDefaultFormation(nationId) {
  const pool = NATIONS[nationId].unitPool
  const front = pool.find((id) => UNITS[id].line === 'front') || pool[0]
  const middle = pool.find((id) => UNITS[id].line === 'middle') || front
  const back = pool.find((id) => UNITS[id].line === 'back') || middle
  const committed = Math.max(1, Math.round(Number(NATIONS[nationId]?.starting?.army || 1000)))
  const frontSoldiers = Math.round(committed * 0.42)
  const middleSoldiers = Math.round(committed * 0.32)

  return {
    formationId: 'balanced',
    front: { unitId: front, soldiers: frontSoldiers, weapon: 'standard', armor: 'standard' },
    middle: { unitId: middle, soldiers: middleSoldiers, weapon: 'standard', armor: 'standard' },
    back: { unitId: back, soldiers: Math.max(1, committed - frontSoldiers - middleSoldiers), weapon: 'standard', armor: 'standard' },
    reserve: 0,
  }
}

export function getOwnedNodes(state, nationId) {
  return Object.values(state.nodes).filter((node) => node.ownerId === nationId)
}

export function getNodeEdges(nodeId) {
  return MAP_EDGES.filter((edge) => edge.a === nodeId || edge.b === nodeId)
}

export function getNeighborIds(nodeId, includeHidden = false) {
  const visible = getNodeEdges(nodeId).map((edge) => (edge.a === nodeId ? edge.b : edge.a))
  if (!includeHidden) return visible

  const hidden = SPECIAL_LINKS.filter((edge) => edge.a === nodeId || edge.b === nodeId).map((edge) =>
    edge.a === nodeId ? edge.b : edge.a,
  )
  return [...new Set([...visible, ...hidden])]
}

export function getAdjacentTargets(state, nationId) {
  const owned = new Set(getOwnedNodes(state, nationId).map((node) => node.id))
  const targets = new Set()
  for (const nodeId of owned) {
    for (const neighbor of getNeighborIds(nodeId)) {
      const node = state.nodes[neighbor]
      if (node && node.ownerId !== nationId) targets.add(neighbor)
    }
  }
  return [...targets].map((id) => state.nodes[id])
}

function isAdjacentAttackTarget(state, nationId, nodeId) {
  return getAdjacentTargets(state, nationId).some((node) => node.id === nodeId)
}

export function canStartDemonRoute(state, nationId = state.playerNationId) {
  return getComprehensivePower(state, nationId) >= GAME_RULES.routePowerRequirement
}

export function getDemonRouteRequirement(state, nationId = state.playerNationId) {
  const currentPower = getComprehensivePower(state, nationId)
  const requiredPower = GAME_RULES.routePowerRequirement
  return {
    currentPower,
    requiredPower,
    canStart: currentPower >= requiredPower,
  }
}

export function getRouteChoiceRequirement(state, nationId = state.playerNationId) {
  return getDemonRouteRequirement(state, nationId)
}

function isDemonDefeated(state) {
  return !state.nations.M01?.alive || !getOwnedNodes(state, 'M01').length
}

export function getAttackLockReason(state, nodeId, nationId = state.playerNationId) {
  const target = state.nodes[nodeId]
  if (!target) return '目标不存在。'
  if (target.ownerId === nationId) return '该城池已经属于我国。'

  const isAdjacent = isAdjacentAttackTarget(state, nationId, nodeId)
  const isDemonTarget = target.ownerId === 'M01'
  const routeRequirement = getRouteChoiceRequirement(state, nationId)

  if (!state.route && !routeRequirement.canStart) {
    return `发动对外战争需要综合国力达到 ${formatNumber(routeRequirement.requiredPower)}，当前为 ${formatNumber(routeRequirement.currentPower)}。`
  }

  if (state.route === 'demon' && !isDemonTarget && !isDemonDefeated(state)) {
    return '讨魔路线进行中，需要先处理魔王城威胁，暂时不能进攻其他国家。'
  }

  if (isDemonTarget) {
    if (state.route === 'demon') return ''
    const requirement = getDemonRouteRequirement(state, nationId)
    if (!requirement.canStart) {
      return `讨伐魔王城需要综合国力达到 ${formatNumber(requirement.requiredPower)}，当前为 ${formatNumber(requirement.currentPower)}。`
    }
    if (state.route === 'conquest') return isAdjacent ? '' : '征服路线下，攻打魔王城也需要先取得相邻领土。'
    return ''
  }

  return isAdjacent ? '' : '目标并不与我国领土相邻。'
}

export function getAttackTargets(state, nationId) {
  const targets = new Map(
    getAdjacentTargets(state, nationId)
      .filter((node) => !getAttackLockReason(state, node.id, nationId))
      .map((node) => [node.id, node]),
  )
  const demonNode = Object.values(state.nodes).find((node) => node.ownerId === 'M01')

  if (
    nationId === state.playerNationId &&
    demonNode &&
    state.route !== 'conquest' &&
    !getAttackLockReason(state, demonNode.id, nationId)
  ) {
    targets.set(demonNode.id, demonNode)
  }

  return [...targets.values()]
}

export function canAttackNode(state, nodeId) {
  return !getAttackLockReason(state, nodeId, state.playerNationId)
}

export function calculateSurpriseScore(state, targetNodeId, attackerNationId = state.playerNationId) {
  const target = state.nodes[targetNodeId]
  if (!target) return 100

  const suggestedGarrison = Math.max(300, target.strategicValue * 25)
  const garrisonRatio = clamp((target.garrison / suggestedGarrison) * 100, 0, 100)
  const intelligenceAdvantage = getNationResource(state, attackerNationId, 'diplomacy') * 0.15
  const hiddenModifier = SPECIAL_LINKS.some(
    (link) =>
      link.ownerHint === attackerNationId &&
      ((state.nodes[link.a]?.ownerId === attackerNationId && link.b === targetNodeId) ||
        (state.nodes[link.b]?.ownerId === attackerNationId && link.a === targetNodeId)),
  )
    ? Math.min(...SPECIAL_LINKS.filter((link) => link.ownerHint === attackerNationId).map((link) => link.surpriseModifier))
    : 0

  return Math.round(
    target.alert * 0.45 + target.defense * 0.2 + garrisonRatio * 0.2 + 50 * 0.15 - intelligenceAdvantage * 0.2 + hiddenModifier,
  )
}

export function getSurpriseState(state, targetNodeId) {
  const score = calculateSurpriseScore(state, targetNodeId)
  if (score < GAME_RULES.surpriseThreshold) return { score, label: '可以偷袭', mode: 'surprise' }
  if (score < GAME_RULES.reconThreshold) return { score, label: '适合侦察', mode: 'recon' }
  return { score, label: '只能宣战', mode: 'declare' }
}

export function advanceOneDay(state) {
  // 每推进一天的总入口。顺序很重要：先完成建设/研究，再增长资源，再让 AI 行动，最后检查事件和结局。
  if (state.gameOver || state.pendingEvent) return state
  const next = cloneGameState(state)
  next.day += 1

  for (const nationId of Object.keys(next.nations)) {
    if (!next.nations[nationId].alive) continue
    processConstruction(next, nationId)
    processResearch(next, nationId)
    tickCooldowns(next.nations[nationId])
    applyDailyNationGrowth(next, nationId)
  }

  runAiStrategicTick(next)
  maybeTriggerRandomEvents(next)
  checkGameOver(next)

  return next
}

function applyDailyNationGrowth(state, nationId) {
  // 每日资源变化由人口、税率、建筑工人、科技、战争疲劳共同决定。
  const nationConfig = NATIONS[nationId]
  const nation = state.nations[nationId]
  const tax = TAX_POLICIES[nation.taxPolicy] || TAX_POLICIES.standard
  const buildingEffects = getBuildingEffects(state, nationId)
  const techEffects = getTechEffects(nation)
  const rates = calculateDailyResourceRates(state, nationId)
  const populationGrowth = nation.population * (nationConfig.growth.population / 100) * nation.growthFactor

  nation.population = Math.round(Math.max(0, nation.population + populationGrowth))
  for (const key of ['food', 'gold', 'wood', 'stone', 'ore', 'knowledge', 'faith', 'weapons', 'armor']) {
    nation[key] = Math.round(Math.max(0, Number(nation[key] || 0) + (rates[key] || 0)))
  }
  nation.army = Math.round(Math.max(0, nation.army + (rates.army || 0)))
  nation.happiness = clamp(nation.happiness + tax.happiness + buildingEffects.happiness - (nation.food <= 0 ? 0.8 : 0), 0, 100)
  nation.stability = clamp(
    nation.stability + tax.stability + (techEffects.stability || 0) - (nation.food <= 0 ? 0.6 : 0) + (nation.happiness > 70 ? 0.03 : 0),
    0,
    100,
  )
  nation.morale = clamp(nation.morale + buildingEffects.morale + (techEffects.morale || 0) - nation.warFatigue / 800, 0, 100)
  nation.warFatigue = clamp(
    nation.warFatigue - (nationConfig.growth.fatigueRecovery + buildingEffects.fatigueRecovery + (techEffects.fatigueRecovery || 0)) * nation.growthFactor,
    0,
    100,
  )
  if (nation.blessingDays > 0) nation.blessingDays -= 1

  applyDefensiveInfrastructure(state, nationId, buildingEffects, techEffects)
}

function processConstruction(state, nationId) {
  const nation = state.nations[nationId]
  if (!nation.constructionQueue?.length) return
  for (const item of nation.constructionQueue) item.remainingDays -= 1
  const completed = nation.constructionQueue.filter((item) => item.remainingDays <= 0)
  nation.constructionQueue = nation.constructionQueue.filter((item) => item.remainingDays > 0)

  for (const item of completed) {
    nation.buildings[item.buildingId] = (nation.buildings[item.buildingId] || 0) + 1
    if (nation.isPlayer) {
      addLog(state, {
        type: 'build',
        title: '建筑完工',
        text: `${BUILDINGS[item.buildingId].name}已经完工，新的产出从今天开始计入。`,
      })
    }
  }
}

function processResearch(state, nationId) {
  const nation = state.nations[nationId]
  if (!nation.currentResearch) return
  nation.currentResearch.remainingDays -= 1
  if (nation.currentResearch.remainingDays > 0) return

  const techId = nation.currentResearch.techId
  nation.technologies.push(techId)
  nation.currentResearch = null
  if (nation.isPlayer) {
    addLog(state, {
      type: 'tech',
      title: '科技完成',
      text: `${TECHNOLOGIES[techId].name}研究完成：${TECHNOLOGIES[techId].unlockText}`,
      major: true,
    })
  }
}

function tickCooldowns(nation) {
  for (const key of Object.keys(nation.actionCooldowns || {})) {
    nation.actionCooldowns[key] = Math.max(0, nation.actionCooldowns[key] - 1)
  }
}

function getBuildingEffects(state, nationId) {
  const nation = state.nations[nationId]
  const effects = {
    food: 0,
    wood: 0,
    stone: 0,
    ore: 0,
    gold: 0,
    knowledge: 0,
    weapons: 0,
    armor: 0,
    recruit: 0,
    morale: 0,
    happiness: 0,
    fatigueRecovery: 0,
    defense: 0,
    alert: 0,
  }

  for (const [buildingId, count] of Object.entries(nation.buildings || {})) {
    const building = BUILDINGS[buildingId]
    if (!building || !count) continue
    for (const [resource, amount] of Object.entries(building.production || {})) {
      effects[resource] = (effects[resource] || 0) + amount * count
    }
    for (const [key, value] of Object.entries(building.modifiers || {})) {
      effects[key] = (effects[key] || 0) + value * count
    }
  }
  return effects
}

export function getPopulationUsage(state, nationId = state.playerNationId) {
  const nation = state.nations[nationId]
  if (!nation) return { total: 0, army: 0, buildingWorkers: 0, busy: 0, idle: 0, overAssigned: 0 }
  ensureNationWorkforce(nation)
  normalizeBuildingWorkers(nation)
  const buildingWorkers = Object.values(nation.buildingWorkers || {}).reduce((sum, value) => sum + Math.max(0, Number(value || 0)), 0)
  const army = Math.max(0, Number(nation.army || 0))
  const total = Math.max(0, Number(nation.population || 0))
  const busy = army + buildingWorkers
  return {
    total,
    army,
    buildingWorkers,
    busy,
    idle: Math.max(0, total - busy),
    overAssigned: Math.max(0, busy - total),
  }
}

export function getBuildingWorkerCapacity(nation, buildingId) {
  const level = Number(nation?.buildings?.[buildingId] || 0)
  if (!level) return 0
  return getBuildingCapacityFromLevel(level)
}

export function calculateDailyResourceRates(state, nationId = state.playerNationId) {
  // 给资源面板显示的“日产出/消耗”也用这个函数，确保 UI 展示和真实结算一致。
  const nation = state.nations[nationId]
  if (!nation) return {}
  ensureNationWorkforce(nation)
  normalizeBuildingWorkers(nation)

  const tax = TAX_POLICIES[nation.taxPolicy] || TAX_POLICIES.standard
  const techEffects = getTechEffects(nation)
  const fatiguePenalty = 1 - nation.warFatigue / 200
  const stabilityFactor = clamp(nation.stability / 75, 0.45, 1.25)
  const blessingFactor = nation.blessingDays > 0 ? 1.12 : 1
  const outputFactor = tax.output * nation.growthFactor * fatiguePenalty * stabilityFactor * blessingFactor
  const atWar = (nation.atWarWith || []).length > 0
  const civilianFoodDemand = ((nation.population || 0) / 1000) * 4.5
  const armyFoodDemand = ((nation.army || 0) / 1000) * (atWar ? 13 : 10)
  const foodDemandFactor = nationId === 'M01' ? 0.22 : 1
  const nationGrowth = NATIONS[nationId]?.growth || {}
  const baseKnowledge = ((nation.population || 0) / 1000) * 0.25 * (1 + (nationGrowth.research || 0) * 3)
  const rates = {
    food: -(civilianFoodDemand + armyFoodDemand) * foodDemandFactor,
    gold: ((nation.population || 0) / 1000) * 3.2 * tax.income,
    wood: 0,
    stone: 0,
    ore: 0,
    knowledge: baseKnowledge,
    faith: nationId === 'N05' ? 2 + ((nation.faith || 0) / 1000) : (nationGrowth.faith || 0) * 3,
    weapons: 0,
    armor: 0,
    army: ((nation.population || 0) / 1000) * 0.5,
  }

  if (nationId === 'M01') {
    rates.food += 42 * nation.growthFactor
    rates.gold += 36 * nation.growthFactor
    rates.ore += 24 * nation.growthFactor
    rates.knowledge += 6 * nation.growthFactor
    rates.army += 14 * nation.growthFactor
  }

  if (nationId === 'N05') {
    rates.knowledge += 2 + Math.min(3, (nation.faith || 0) / 180)
    rates.gold += 4
  }

  for (const [buildingId, count] of Object.entries(nation.buildings || {})) {
    const building = BUILDINGS[buildingId]
    const level = Number(count || 0)
    if (!building || !level) continue
    const workers = Math.max(0, Number(nation.buildingWorkers?.[buildingId] || 0))
    const capacity = getBuildingWorkerCapacity(nation, buildingId)
    const workerFactor = capacity > 0 ? clamp(workers / capacity, 0, 1.25) : 0
    for (const [resource, amount] of Object.entries(building.production || {})) {
      const techFactor =
        resource === 'food'
          ? 1 + (techEffects.food || 0)
          : resource === 'gold'
            ? 1 + (techEffects.gold || 0)
            : resource === 'ore'
              ? 1 + (techEffects.industry || 0)
              : resource === 'knowledge'
                ? 1 + (techEffects.knowledge || 0)
                : resource === 'weapons' || resource === 'armor'
                  ? 1 + (techEffects.equipment || 0)
                  : 1
      rates[resource] = (rates[resource] || 0) + amount * level * workerFactor * outputFactor * techFactor
    }
    if (building.modifiers?.recruit) {
      rates.army += workers * 0.012 * (1 + building.modifiers.recruit + (techEffects.recruit || 0)) * nation.growthFactor
    }
  }

  if (nationId === 'N05') rates.faith += Math.max(0, Number(nation.buildingWorkers?.academy || 0)) * 0.015
  return Object.fromEntries(Object.entries(rates).map(([key, value]) => [key, Math.round(value)]))
}

function ensureNationWorkforce(nation) {
  if (!nation.buildingWorkers) nation.buildingWorkers = {}
  for (const buildingId of Object.keys(BUILDINGS)) {
    if (nation.buildingWorkers[buildingId] == null) nation.buildingWorkers[buildingId] = 0
  }
}

function normalizeBuildingWorkers(nation) {
  ensureNationWorkforce(nation)
  for (const buildingId of Object.keys(nation.buildingWorkers)) {
    const capacity = getBuildingWorkerCapacity(nation, buildingId)
    nation.buildingWorkers[buildingId] = clamp(Math.round(Number(nation.buildingWorkers[buildingId] || 0)), 0, capacity)
  }
}

function getTechEffects(nation) {
  const effects = {}
  for (const techId of nation.technologies || []) {
    const tech = TECHNOLOGIES[techId]
    for (const [key, value] of Object.entries(tech?.modifiers || {})) {
      effects[key] = (effects[key] || 0) + value
    }
  }
  return effects
}

function applyDefensiveInfrastructure(state, nationId, buildingEffects, techEffects) {
  const defenseBonus = (buildingEffects.defense || 0) + (techEffects.defense || 0)
  const alertBonus = (buildingEffects.alert || 0) + (techEffects.alert || 0)
  if (!defenseBonus && !alertBonus) return
  for (const node of getOwnedNodes(state, nationId)) {
    node.defense = clamp(node.defense + defenseBonus * 0.01, 0, 120)
    node.alert = clamp(node.alert + alertBonus * 0.01, 0, 120)
  }
}

function maybeTriggerRandomEvents(state) {
  // 玩家事件优先检查；如果玩家事件需要处理，就不继续触发 AI 事件，避免同一天弹太多东西。
  maybeTriggerPlayerRandomEvent(state)
  if (state.pendingEvent) return
  maybeTriggerAiNationRandomEvents(state)
}

function maybeTriggerPlayerRandomEvent(state) {
  // 玩家事件分两类：重大事件进入 pendingEvent 等玩家选择；普通事件自动选择默认处理方式并写入日志。
  const player = state.nations[state.playerNationId]
  if (state.pendingEvent) return
  player.eventCooldown = Math.min(Number(player.eventCooldown || PLAYER_MINOR_EVENT_COOLDOWN[1]), PLAYER_MINOR_EVENT_COOLDOWN[1])
  if (state.day - player.lastEventDay < player.eventCooldown) return

  const candidate = chooseEventCandidate(state, state.playerNationId, EVENT_POOL)
  if (!candidate) return

  const { event, node } = candidate
  const pendingEvent = createInteractiveEvent(state, event, node, state.playerNationId)
  if (pendingEvent.major && state.pauseOnMajorEvent) {
    state.pendingEvent = pendingEvent
    state.paused = true
  } else {
    autoResolvePlayerEvent(state, pendingEvent, node)
  }
  player.lastEventDay = state.day
  player.eventCooldown = getPlayerEventCooldown(pendingEvent)
}

function maybeTriggerAiNationRandomEvents(state) {
  // AI 国家也会发生本地随机事件，但不弹窗；结果直接结算并记录为情报/世界日志。
  const lastAiEventDay = Number(state.lastAiEventDay || 0)
  const aiEventCooldown = Math.min(Number(state.aiEventCooldown || AI_GLOBAL_EVENT_COOLDOWN_PEACE[1]), AI_GLOBAL_EVENT_COOLDOWN_PEACE[1])
  if (state.day - lastAiEventDay < aiEventCooldown) return

  const aiNationIds = shuffleItems(
    Object.keys(state.nations).filter((nationId) => nationId !== state.playerNationId && state.nations[nationId]?.alive),
  )
  const maxEventsPerDay = state.route ? 2 : 1
  let triggered = 0

  for (const nationId of aiNationIds) {
    if (triggered >= maxEventsPerDay) break
    const nation = state.nations[nationId]
    const lastEventDay = Number(nation.lastEventDay || 0)
    const eventCooldown = Math.min(Number(nation.eventCooldown || AI_INITIAL_EVENT_COOLDOWN[1]), AI_INITIAL_EVENT_COOLDOWN[1])
    if (state.day - lastEventDay < eventCooldown) continue

    if (Math.random() > getAiRandomEventChance(state, nationId)) {
      nation.lastEventDay = state.day
      nation.eventCooldown = randomInt(...AI_EVENT_MISS_COOLDOWN)
      continue
    }

    const candidate = chooseEventCandidate(state, nationId, AI_EVENT_POOL)
    if (!candidate) {
      nation.lastEventDay = state.day
      nation.eventCooldown = randomInt(...AI_EVENT_EMPTY_COOLDOWN)
      continue
    }

    applyAiRandomEvent(state, nationId, candidate.event, candidate.node)
    nation.lastEventDay = state.day
    nation.eventCooldown = getAiEventCooldown(candidate.event)
    state.lastAiEventDay = state.day
    state.aiEventCooldown = state.route
      ? randomInt(...AI_GLOBAL_EVENT_COOLDOWN_ACTIVE_ROUTE)
      : randomInt(...AI_GLOBAL_EVENT_COOLDOWN_PEACE)
    triggered += 1
  }
}

function autoResolvePlayerEvent(state, event, node) {
  const choice = getAutoEventChoice(event)
  const resultText = applyEventChoiceEffect(state, event, choice.id, node)
  if (!state.eventHistory) state.eventHistory = []
  state.eventHistory.unshift({
    ...event,
    resolvedDay: state.day,
    choiceId: choice.id,
    choiceLabel: `${choice.label}（自动处理）`,
    resultText,
    autoResolved: true,
  })
  state.eventHistory = state.eventHistory.slice(0, 80)

  addLog(state, {
    type: 'event',
    title: `${event.title}：${choice.label}`,
    text: `${resultText}（普通事件已自动按预案处理，可在事件记录中回看。）`,
    major: false,
  })
}

function getAutoEventChoice(event) {
  const preferredChoices = {
    foodLoss: 'relief',
    oreLoss: 'rescue',
    harvest: 'store',
    bandits: 'suppress',
    caravan: 'fairTrade',
    pilgrimage: 'blessPeople',
  }
  const preferredId = preferredChoices[event.effect]
  return event.options.find((item) => item.id === preferredId) || event.options[0]
}

function getPlayerEventCooldown(event) {
  if (event.major) return randomInt(...PLAYER_MAJOR_EVENT_COOLDOWN)
  return randomInt(...PLAYER_MINOR_EVENT_COOLDOWN)
}

function getAiEventCooldown(event) {
  const min = Math.max(2, Math.floor((event.minDay || 4) * 0.55))
  const max = Math.max(min + 1, Math.ceil((event.maxDay || 8) * 0.65))
  return randomInt(min, max)
}

function chooseEventCandidate(state, nationId, pool) {
  // 事件池先按条件筛选，再按权重抽取。条件负责“能不能发生”，权重负责“更容易发生什么”。
  const nation = state.nations[nationId]
  const ownedNodes = getOwnedNodes(state, nationId)
  if (!nation || !ownedNodes.length) return null

  const candidates = []
  for (const node of ownedNodes) {
    for (const event of pool) {
      if (!event.condition?.({ state, nation, nationId, node })) continue
      candidates.push({ event, node, weight: getEventWeight(state, nationId, event) })
    }
  }
  return pickWeighted(candidates)
}

function getEventWeight(state, nationId, event) {
  const difficulty = DIFFICULTIES[state.difficultyId] || DIFFICULTIES.standard
  let weight = Number(event.weight || 1)
  if (nationId === 'M01') weight *= 1.25
  if (['aiCivilUnrest', 'aiGranaryRelief'].includes(event.effect)) weight *= difficulty.negativeEventWeight || 1
  if (state.route === 'demon' && event.effect === 'demonMuster') weight *= 1.2
  return Math.max(0.1, weight)
}

function pickWeighted(candidates) {
  if (!candidates.length) return null
  const total = candidates.reduce((sum, item) => sum + item.weight, 0)
  let roll = Math.random() * total
  for (const item of candidates) {
    roll -= item.weight
    if (roll <= 0) return item
  }
  return candidates[candidates.length - 1]
}

function getAiRandomEventChance(state, nationId) {
  const nation = state.nations[nationId]
  let chance = nationId === 'M01' ? 0.68 : 0.52
  if ((nation.atWarWith || []).length) chance += 0.08
  if (state.route === 'conquest') chance += nationId === 'M01' ? 0.08 : 0.04
  if (state.route === 'demon' && nationId === 'M01') chance += 0.08
  if (nation.stability < 45 || nation.food < nation.population * 0.18) chance += 0.08
  return clamp(chance, 0.25, 0.82)
}

function shuffleItems(items) {
  const result = [...items]
  for (let i = result.length - 1; i > 0; i -= 1) {
    const j = randomInt(0, i)
    ;[result[i], result[j]] = [result[j], result[i]]
  }
  return result
}

function createInteractiveEvent(state, event, node, nationId = state.playerNationId) {
  const templates = {
    foodLoss: {
      major: false,
      description: `${node.name}遭遇洪涝，田地与道路被水淹没。地方官请求国库拨款赈灾，也有人建议先保住粮仓与军需。`,
      options: [
        { id: 'relief', label: '拨款赈灾', description: '花费金币，减少粮食损失，提高幸福与稳定。' },
        { id: 'protectGranary', label: '保住粮仓', description: '粮食损失较低，但当地发展和幸福下降。' },
        { id: 'localSelfHelp', label: '地方自救', description: '国库无消耗，但损失更不可控。' },
      ],
    },
    oreLoss: {
      major: false,
      description: `${node.name}的矿脉发生坍塌，矿工被困，工坊要求尽快恢复开采。`,
      options: [
        { id: 'rescue', label: '全力救援', description: '消耗金币和木材，减少损失，提高稳定。' },
        { id: 'resume', label: '尽快复工', description: '保住矿物产出，但稳定和幸福下降。' },
        { id: 'seal', label: '封闭矿段', description: '矿物损失较高，但降低后续风险。' },
      ],
    },
    harvest: {
      major: false,
      description: `${node.name}迎来丰收。粮仓很快堆满，商人与农户都在等待王令。`,
      options: [
        { id: 'store', label: '国家收粮', description: '花费金币，获得更多粮食与稳定。' },
        { id: 'trade', label: '开放贸易', description: '获得金币和外交影响力，粮食收益较少。' },
        { id: 'celebrate', label: '举行庆典', description: '粮食收益中等，幸福上升。' },
      ],
    },
    bandits: {
      major: false,
      description: `${node.name}附近出现盗匪和逃兵，他们袭击商队，也可能被敌国间谍利用。`,
      options: [
        { id: 'suppress', label: '派兵清剿', description: '消耗少量兵力和金币，提高警戒。' },
        { id: 'recruitBandits', label: '招安可用者', description: '获得少量兵力，但稳定略降。' },
        { id: 'payOff', label: '花钱息事', description: '损失金币，避免短期动乱。' },
      ],
    },
    rebellion: {
      major: true,
      description: `高税、饥荒或战争疲劳让民怨聚集，几座城镇开始传出反抗口号。若处理不当，局势会继续恶化。`,
      options: [
        { id: 'concession', label: '安抚让步', description: '花费金币，恢复幸福和稳定。' },
        { id: 'crackdown', label: '强力镇压', description: '短期稳定，但增加战争疲劳和人口损失。' },
        { id: 'investigate', label: '追查幕后', description: '花费金币，温和恢复稳定。' },
      ],
    },
    caravan: {
      major: false,
      description: `一支跨国商队抵达边境，带来了货物、消息和来自其他国家的试探。`,
      options: [
        { id: 'fairTrade', label: '公平交易', description: '获得金币并提升外交影响力。' },
        { id: 'heavyTariff', label: '征收重税', description: '获得更多金币，但外交影响力下降。' },
        { id: 'escort', label: '派兵护送', description: '花费金币，提升外交和警戒。' },
      ],
    },
    demonRaid: {
      major: true,
      description: `${node.name}附近发现魔族小股部队。它们不像要攻城，更像是在试探防线。`,
      options: [
        { id: 'intercept', label: '主动迎击', description: '发生小规模伤亡，提高士气和警戒。' },
        { id: 'fortify', label: '固守城池', description: '提高警戒和城防，粮食略有损失。' },
        { id: 'requestAlliance', label: '通报各国', description: '提高外交影响力，推动讨魔合作。' },
      ],
    },
    pilgrimage: {
      major: false,
      description: `朝圣者抵达圣地，信众希望得到祝福，教会也可以借机扩大影响。`,
      options: [
        { id: 'blessPeople', label: '赐福民众', description: '消耗少量信仰，提高幸福和稳定。' },
        { id: 'collectDonation', label: '接受捐献', description: '获得金币和信仰。' },
        { id: 'missionary', label: '组织传教团', description: '提升信仰与外交影响力。' },
      ],
    },
  }

  const template = templates[event.effect] || {
    major: false,
    description: `${node.name}发生了一件需要裁决的事件。`,
    options: [{ id: 'default', label: '谨慎处理', description: '获得中等结果。' }],
  }

  return {
    id: cryptoId(),
    eventId: event.id,
    effect: event.effect,
    title: event.name,
    type: event.type,
    major: template.major,
    day: state.day,
    nodeId: node.id,
    nationId,
    description: template.description,
    options: template.options,
  }
}

export function resolvePendingEventChoice(state, choiceId) {
  // 玩家事件的唯一结算入口。选择效果结算后会进入历史记录，并清空 pendingEvent。
  if (!state.pendingEvent) return state
  const next = cloneGameState(state)
  const pending = next.pendingEvent
  const node = next.nodes[pending.nodeId]
  const choice = pending.options.find((item) => item.id === choiceId) || pending.options[0]
  const resultText = applyEventChoiceEffect(next, pending, choice.id, node)

  next.eventHistory.unshift({
    ...pending,
    resolvedDay: next.day,
    choiceId: choice.id,
    choiceLabel: choice.label,
    resultText,
  })
  next.eventHistory = next.eventHistory.slice(0, 80)
  next.pendingEvent = null

  addLog(next, {
    type: 'event',
    title: `${pending.title}：${choice.label}`,
    text: resultText,
    major: pending.major,
  })
  checkGameOver(next)
  return next
}

function applyEventChoiceEffect(state, event, choiceId, node) {
  const nation = state.nations[event.nationId || state.playerNationId]
  switch (event.effect) {
    case 'foodLoss':
      return resolveFoodLossChoice(nation, node, choiceId)
    case 'oreLoss':
      return resolveOreLossChoice(nation, node, choiceId)
    case 'harvest':
      return resolveHarvestChoice(nation, node, choiceId)
    case 'bandits':
      return resolveBanditChoice(nation, node, choiceId)
    case 'rebellion':
      return resolveRebellionChoice(nation, choiceId)
    case 'caravan':
      return resolveCaravanChoice(nation, node, choiceId)
    case 'demonRaid':
      return resolveDemonRaidChoice(state, nation, node, choiceId)
    case 'pilgrimage':
      return resolvePilgrimageChoice(nation, choiceId)
    default:
      nation.stability = clamp(nation.stability + 1, 0, 100)
      return '事件已经谨慎处理，国家状态略有好转。'
  }
}

function resolveFoodLossChoice(nation, node, choiceId) {
  if (choiceId === 'relief') {
    const gold = Math.min(nation.gold, randomInt(60, 130))
    nation.gold -= gold
    const loss = Math.round(nation.food * randomFloat(0.015, 0.035))
    nation.food = Math.max(0, nation.food - loss)
    nation.happiness = clamp(nation.happiness + 4, 0, 100)
    nation.stability = clamp(nation.stability + 2, 0, 100)
    node.development = clamp(node.development - 1, 0, 100)
    return `国库拨出 ${formatNumber(gold)} 金币赈灾，粮食损失 ${formatNumber(loss)}。民众记住了这次救济，幸福与稳定上升。`
  }
  if (choiceId === 'protectGranary') {
    const loss = Math.round(nation.food * randomFloat(0.02, 0.045))
    nation.food = Math.max(0, nation.food - loss)
    nation.happiness = clamp(nation.happiness - 2, 0, 100)
    node.development = clamp(node.development - 5, 0, 100)
    return `军需粮仓保住了，粮食损失 ${formatNumber(loss)}，但地方恢复缓慢，幸福与发展度下降。`
  }
  const loss = Math.round(nation.food * randomFloat(0.05, 0.1))
  nation.food = Math.max(0, nation.food - loss)
  nation.happiness = clamp(nation.happiness - 4, 0, 100)
  node.development = clamp(node.development - 6, 0, 100)
  return `地方自救效果有限，粮食损失 ${formatNumber(loss)}，当地发展与民心都受损。`
}

function resolveOreLossChoice(nation, node, choiceId) {
  if (choiceId === 'rescue') {
    const gold = Math.min(nation.gold, randomInt(45, 90))
    const wood = Math.min(nation.wood || 0, randomInt(30, 70))
    nation.gold -= gold
    nation.wood = Math.max(0, (nation.wood || 0) - wood)
    const loss = Math.round((nation.ore || 0) * randomFloat(0.015, 0.035))
    nation.ore = Math.max(0, (nation.ore || 0) - loss)
    nation.stability = clamp(nation.stability + 2, 0, 100)
    return `救援队消耗金币 ${formatNumber(gold)}、木材 ${formatNumber(wood)}，矿物损失控制在 ${formatNumber(loss)}，矿工家属的愤怒被安抚。`
  }
  if (choiceId === 'resume') {
    const loss = Math.round((nation.ore || 0) * randomFloat(0.01, 0.025))
    nation.ore = Math.max(0, (nation.ore || 0) - loss)
    nation.happiness = clamp(nation.happiness - 4, 0, 100)
    nation.stability = clamp(nation.stability - 3, 0, 100)
    return `矿场很快复工，矿物只损失 ${formatNumber(loss)}，但强行复工激起不满，幸福与稳定下降。`
  }
  const loss = Math.round((nation.ore || 0) * randomFloat(0.05, 0.1))
  nation.ore = Math.max(0, (nation.ore || 0) - loss)
  node.orePotential = clamp(node.orePotential - 4, 0, 100)
  nation.stability = clamp(nation.stability + 1, 0, 100)
  return `危险矿段被封闭，矿物损失 ${formatNumber(loss)}，该城矿物潜力下降，但长期风险降低。`
}

function resolveHarvestChoice(nation, node, choiceId) {
  if (choiceId === 'store') {
    const cost = Math.min(nation.gold, randomInt(40, 90))
    nation.gold -= cost
    const gain = Math.round(ownedFoodBase(node) * randomFloat(0.18, 0.32))
    nation.food += gain
    nation.stability = clamp(nation.stability + 2, 0, 100)
    return `国家收购余粮，花费 ${formatNumber(cost)} 金币，粮食增加 ${formatNumber(gain)}，粮仓让民心安定。`
  }
  if (choiceId === 'trade') {
    const foodGain = Math.round(ownedFoodBase(node) * randomFloat(0.08, 0.16))
    const goldGain = randomInt(60, 150)
    nation.food += foodGain
    nation.gold += goldGain
    nation.diplomacy = clamp(nation.diplomacy + 3, 0, 100)
    return `商路被打开，粮食增加 ${formatNumber(foodGain)}，金币增加 ${formatNumber(goldGain)}，外交影响力上升。`
  }
  const gain = Math.round(ownedFoodBase(node) * randomFloat(0.1, 0.2))
  nation.food += gain
  nation.happiness = clamp(nation.happiness + 5, 0, 100)
  return `庆典让丰收变成了全国的好消息，粮食增加 ${formatNumber(gain)}，幸福明显上升。`
}

function resolveBanditChoice(nation, node, choiceId) {
  if (choiceId === 'suppress') {
    const gold = Math.min(nation.gold, randomInt(30, 70))
    const loss = Math.round(nation.army * randomFloat(0.002, 0.006))
    nation.gold -= gold
    nation.army = Math.max(0, nation.army - loss)
    node.alert = clamp(node.alert + 10, 0, 100)
    return `军队清剿盗匪，消耗 ${formatNumber(gold)} 金币，损失 ${formatNumber(loss)} 名士兵，目标区域警戒提高。`
  }
  if (choiceId === 'recruitBandits') {
    const recruits = randomInt(30, 90)
    nation.army += recruits
    nation.stability = clamp(nation.stability - 2, 0, 100)
    node.alert = clamp(node.alert + 3, 0, 100)
    return `部分盗匪被招安，军队增加 ${formatNumber(recruits)}，但民众对这批人的纪律仍有疑虑，稳定略降。`
  }
  const loss = Math.round(nation.gold * randomFloat(0.035, 0.075))
  nation.gold = Math.max(0, nation.gold - loss)
  node.alert = clamp(node.alert + 2, 0, 100)
  return `地方用钱摆平了盗匪，金币损失 ${formatNumber(loss)}。短期平静了，但隐患仍在。`
}

function resolveRebellionChoice(nation, choiceId) {
  if (choiceId === 'concession') {
    const gold = Math.min(nation.gold, randomInt(80, 180))
    nation.gold -= gold
    nation.happiness = clamp(nation.happiness + 8, 0, 100)
    nation.stability = clamp(nation.stability + 7, 0, 100)
    nation.warFatigue = clamp(nation.warFatigue - 3, 0, 100)
    return `你以减免、赈济和公开承诺换取平静，花费 ${formatNumber(gold)} 金币，幸福与稳定回升。`
  }
  if (choiceId === 'crackdown') {
    const popLoss = Math.round(nation.population * randomFloat(0.002, 0.006))
    nation.population = Math.max(0, nation.population - popLoss)
    nation.stability = clamp(nation.stability + 4, 0, 100)
    nation.happiness = clamp(nation.happiness - 8, 0, 100)
    nation.warFatigue = clamp(nation.warFatigue + 7, 0, 100)
    return `镇压迅速压住了苗头，人口损失 ${formatNumber(popLoss)}，稳定短期回升，但幸福下降、战争疲劳上升。`
  }
  const gold = Math.min(nation.gold, randomInt(50, 120))
  nation.gold -= gold
  nation.stability = clamp(nation.stability + 3, 0, 100)
  nation.diplomacy = clamp(nation.diplomacy + 1, 0, 100)
  return `调查组追查煽动者，消耗 ${formatNumber(gold)} 金币。局势暂时缓和，稳定小幅恢复。`
}

function resolveCaravanChoice(nation, node, choiceId) {
  if (choiceId === 'fairTrade') {
    const gain = randomInt(60, 140)
    nation.gold += gain
    nation.diplomacy = clamp(nation.diplomacy + 4, 0, 100)
    return `公平交易带来 ${formatNumber(gain)} 金币，商队称赞你的信誉，外交影响力上升。`
  }
  if (choiceId === 'heavyTariff') {
    const gain = randomInt(110, 240)
    nation.gold += gain
    nation.diplomacy = clamp(nation.diplomacy - 3, 0, 100)
    return `重税让国库增加 ${formatNumber(gain)} 金币，但商队将不满带去了其他国家。`
  }
  const cost = Math.min(nation.gold, randomInt(35, 80))
  nation.gold -= cost
  nation.diplomacy = clamp(nation.diplomacy + 6, 0, 100)
  node.alert = clamp(node.alert + 4, 0, 100)
  return `护送商队消耗 ${formatNumber(cost)} 金币，外交影响力与边境警戒提高。`
}

function resolveDemonRaidChoice(state, nation, node, choiceId) {
  if (choiceId === 'intercept') {
    const soldierLoss = Math.round(nation.army * randomFloat(0.006, 0.015))
    nation.army = Math.max(0, nation.army - soldierLoss)
    nation.morale = clamp(nation.morale + 5, 0, 100)
    node.alert = clamp(node.alert + 12, 0, 100)
    return `边军主动迎击，损失 ${formatNumber(soldierLoss)} 名士兵，但打退了魔族斥候，士气和警戒提高。`
  }
  if (choiceId === 'fortify') {
    const foodLoss = randomInt(40, 100)
    nation.food = Math.max(0, nation.food - foodLoss)
    node.alert = clamp(node.alert + 14, 0, 100)
    node.defense = clamp(node.defense + 3, 0, 120)
    return `守军收缩防线，粮食损失 ${formatNumber(foodLoss)}，但${node.name}警戒和城防提高。`
  }
  nation.diplomacy = clamp(nation.diplomacy + 6, 0, 100)
  for (const other of Object.keys(nation.relations || {})) {
    if (other !== 'M01') nation.relations[other] = clamp(nation.relations[other] + 3, -100, 100)
  }
  state.route = state.route || 'demon'
  return `你将魔族动向通报各国。外交影响力提高，各国对魔王城的警戒更深，讨魔路线开始浮现。`
}

function resolvePilgrimageChoice(nation, choiceId) {
  if (choiceId === 'blessPeople') {
    const cost = Math.min(nation.faith || 0, randomInt(20, 45))
    nation.faith = Math.max(0, (nation.faith || 0) - cost)
    nation.happiness = clamp(nation.happiness + 6, 0, 100)
    nation.stability = clamp(nation.stability + 4, 0, 100)
    return `圣职者为民众赐福，消耗信仰 ${formatNumber(cost)}，幸福与稳定上升。`
  }
  if (choiceId === 'collectDonation') {
    const faithGain = randomInt(15, 45)
    const goldGain = randomInt(60, 150)
    nation.faith += faithGain
    nation.gold += goldGain
    return `朝圣捐献充实了圣库，信仰增加 ${formatNumber(faithGain)}，金币增加 ${formatNumber(goldGain)}。`
  }
  const faithGain = randomInt(25, 60)
  nation.faith += faithGain
  nation.diplomacy = clamp(nation.diplomacy + 4, 0, 100)
  return `传教团带着圣徽前往各地，信仰增加 ${formatNumber(faithGain)}，外交影响力提高。`
}

function applyAiRandomEvent(state, nationId, event, node) {
  // AI 事件只走本地数值规则；AI 文案补全在后端 gameService 里做。
  const result = resolveAiEventEffect(state, nationId, event, node)
  recordAiEventIntel(state, nationId, event, node, result)
}

function resolveAiEventEffect(state, nationId, event, node) {
  const nation = state.nations[nationId]
  const nationName = NATIONS[nationId]?.name || '未知势力'
  let text = ''
  let publicText = ''
  let major = false

  switch (event.effect) {
    case 'aiGranaryRelief': {
      const gold = Math.min(nation.gold || 0, randomInt(35, 90))
      const foodGain = randomInt(100, 240) + Math.round(ownedFoodBase(node) * randomFloat(0.03, 0.07))
      nation.gold = Math.max(0, (nation.gold || 0) - gold)
      nation.food = Math.max(0, (nation.food || 0) + foodGain)
      nation.stability = clamp(nation.stability + 1, 0, 100)
      nation.happiness = clamp(nation.happiness + 1, 0, 100)
      text = `${nationName}调拨粮仓，消耗 ${formatNumber(gold)} 金币，粮食增加 ${formatNumber(foodGain)}，民心略微安定。`
      publicText = `${nationName}正在补充粮仓，短期粮食压力有所缓和。`
      break
    }
    case 'aiCivilUnrest': {
      const goldLoss = Math.round((nation.gold || 0) * randomFloat(0.015, 0.04))
      const popLoss = Math.round((nation.population || 0) * randomFloat(0.001, 0.0035))
      nation.gold = Math.max(0, (nation.gold || 0) - goldLoss)
      nation.population = Math.max(0, (nation.population || 0) - popLoss)
      nation.stability = clamp(nation.stability - 3, 0, 100)
      nation.happiness = clamp(nation.happiness - 2, 0, 100)
      nation.warFatigue = clamp(nation.warFatigue + 2, 0, 100)
      node.alert = clamp(node.alert + 5, 0, 100)
      major = nation.stability < 35
      text = `${nationName}爆发地方骚动，金币损失 ${formatNumber(goldLoss)}，人口流失 ${formatNumber(popLoss)}，稳定下降。`
      publicText = `${nationName}内部出现骚动，国内稳定受到影响。`
      break
    }
    case 'aiBorderLockdown': {
      const gold = Math.min(nation.gold || 0, randomInt(25, 70))
      nation.gold = Math.max(0, (nation.gold || 0) - gold)
      node.alert = clamp(node.alert + randomInt(8, 16), 0, 100)
      node.defense = clamp(node.defense + randomInt(1, 3), 0, 120)
      nation.happiness = clamp(nation.happiness - 1, 0, 100)
      text = `${nationName}在${node.name}实施边境戒严，消耗 ${formatNumber(gold)} 金币，警戒与城防上升。`
      publicText = `${nationName}加强了${node.name}的边境戒备。`
      break
    }
    case 'aiTradeBoom': {
      const goldGain = randomInt(70, 180)
      const foodGain = randomInt(40, 120)
      nation.gold += goldGain
      nation.food += foodGain
      nation.diplomacy = clamp(nation.diplomacy + 2, 0, 100)
      if (nationId !== 'M01') changeRelation(state, nationId, state.playerNationId, 1)
      text = `${nationName}商路繁荣，金币增加 ${formatNumber(goldGain)}，粮食增加 ${formatNumber(foodGain)}，外交影响力略升。`
      publicText = `${nationName}近期贸易活跃，国库收入有所增加。`
      break
    }
    case 'aiRecruitmentDrive': {
      const recruits = Math.max(35, Math.round((nation.population || 0) * randomFloat(0.006, 0.014)))
      const foodCost = Math.min(nation.food || 0, randomInt(60, 160))
      nation.army = Math.max(0, (nation.army || 0) + recruits)
      nation.food = Math.max(0, (nation.food || 0) - foodCost)
      nation.morale = clamp(nation.morale + 2, 0, 100)
      nation.happiness = clamp(nation.happiness - 1, 0, 100)
      text = `${nationName}进行征兵动员，军队增加 ${formatNumber(recruits)}，消耗粮食 ${formatNumber(foodCost)}。`
      publicText = `${nationName}正在扩充军队，边境军力有所增长。`
      break
    }
    case 'aiScholarCouncil': {
      const gold = Math.min(nation.gold || 0, randomInt(25, 80))
      const knowledgeGain = randomInt(18, 55)
      nation.gold = Math.max(0, (nation.gold || 0) - gold)
      nation.knowledge = Math.max(0, (nation.knowledge || 0) + knowledgeGain)
      if (nation.currentResearch?.remainingDays > 1) nation.currentResearch.remainingDays -= 1
      text = `${nationName}召开学者议会，消耗 ${formatNumber(gold)} 金币，知识增加 ${formatNumber(knowledgeGain)}。`
      publicText = `${nationName}的研究机构近期较为活跃。`
      break
    }
    case 'humanTradeCharter': {
      const goldGain = randomInt(100, 220)
      const foodGain = randomInt(90, 180)
      nation.gold += goldGain
      nation.food += foodGain
      nation.diplomacy = clamp(nation.diplomacy + 3, 0, 100)
      changeRelation(state, nationId, state.playerNationId, 1)
      text = `${nationName}签发王都商约，金币增加 ${formatNumber(goldGain)}，粮食增加 ${formatNumber(foodGain)}，外交影响力提高。`
      publicText = `${nationName}通过新商约扩大了贸易收益。`
      break
    }
    case 'elfForestRite': {
      const knowledgeGain = randomInt(28, 70)
      const crystalGain = randomInt(20, 55)
      nation.knowledge = Math.max(0, (nation.knowledge || 0) + knowledgeGain)
      nation.magicCrystal = Math.max(0, (nation.magicCrystal || 0) + crystalGain)
      nation.happiness = clamp(nation.happiness + 2, 0, 100)
      node.alert = clamp(node.alert + 2, 0, 100)
      text = `${nationName}举行古林仪式，知识增加 ${formatNumber(knowledgeGain)}，魔晶增加 ${formatNumber(crystalGain)}。`
      publicText = `${nationName}的森林仪式增强了奥术储备。`
      break
    }
    case 'beastClanMigration': {
      const popGain = Math.max(40, Math.round((nation.population || 0) * randomFloat(0.012, 0.028)))
      const recruits = randomInt(55, 150)
      const foodCost = Math.min(nation.food || 0, randomInt(80, 210))
      nation.population = Math.max(0, (nation.population || 0) + popGain)
      nation.army = Math.max(0, (nation.army || 0) + recruits)
      nation.food = Math.max(0, (nation.food || 0) - foodCost)
      nation.happiness = clamp(nation.happiness + 2, 0, 100)
      nation.stability = clamp(nation.stability - 1, 0, 100)
      text = `${nationName}接纳部族迁徙，人口增加 ${formatNumber(popGain)}，军队增加 ${formatNumber(recruits)}，粮食消耗 ${formatNumber(foodCost)}。`
      publicText = `${nationName}有新的部族加入，人口与兵源有所增长。`
      break
    }
    case 'dwarfRuneForge': {
      const oreCost = Math.min(nation.ore || 0, randomInt(45, 110))
      const weaponGain = randomInt(70, 150)
      const armorGain = randomInt(55, 130)
      nation.ore = Math.max(0, (nation.ore || 0) - oreCost)
      nation.weapons = Math.max(0, (nation.weapons || 0) + weaponGain)
      nation.armor = Math.max(0, (nation.armor || 0) + armorGain)
      nation.morale = clamp(nation.morale + 2, 0, 100)
      text = `${nationName}启动符文锻炉，矿物消耗 ${formatNumber(oreCost)}，武器增加 ${formatNumber(weaponGain)}，护甲增加 ${formatNumber(armorGain)}。`
      publicText = `${nationName}的军工产出增强，装备储备上升。`
      break
    }
    case 'holyPilgrimage': {
      const faithGain = randomInt(45, 95)
      const goldGain = randomInt(55, 140)
      nation.faith = Math.max(0, (nation.faith || 0) + faithGain)
      nation.gold = Math.max(0, (nation.gold || 0) + goldGain)
      nation.stability = clamp(nation.stability + 2, 0, 100)
      nation.diplomacy = clamp(nation.diplomacy + 2, 0, 100)
      changeRelation(state, nationId, state.playerNationId, 1)
      text = `${nationName}组织圣谕巡礼，信仰增加 ${formatNumber(faithGain)}，金币增加 ${formatNumber(goldGain)}，稳定与外交提高。`
      publicText = `${nationName}的朝圣活动扩大了宗教影响。`
      break
    }
    case 'demonMuster': {
      const armyGain = Math.max(160, Math.round((nation.army || 0) * randomFloat(0.025, 0.05)))
      const oreCost = Math.min(nation.ore || 0, randomInt(80, 180))
      nation.army = Math.max(0, (nation.army || 0) + armyGain)
      nation.ore = Math.max(0, (nation.ore || 0) - oreCost)
      nation.morale = clamp(nation.morale + 2, 0, 100)
      if (node) node.garrison = Math.max(node.garrison || 0, Math.round((node.garrison || 0) + armyGain * 0.55))
      major = true
      text = `${nationName}完成深渊军团整编，军队增加 ${formatNumber(armyGain)}，矿物消耗 ${formatNumber(oreCost)}，士气上升。`
      publicText = `魔王城深处传出战鼓，恶魔军团规模继续扩大。`
      break
    }
    case 'demonMiasma': {
      const armyGain = Math.max(80, Math.round((nation.army || 0) * randomFloat(0.01, 0.025)))
      const knowledgeGain = randomInt(12, 35)
      nation.army = Math.max(0, (nation.army || 0) + armyGain)
      nation.knowledge = Math.max(0, (nation.knowledge || 0) + knowledgeGain)
      nation.morale = clamp(nation.morale + 1, 0, 100)
      for (const neighborId of getNeighborIds(node.id)) {
        const neighbor = state.nodes[neighborId]
        if (!neighbor || neighbor.ownerId === 'M01') continue
        neighbor.alert = clamp(neighbor.alert + 4, 0, 100)
        const owner = state.nations[neighbor.ownerId]
        if (owner) owner.morale = clamp(owner.morale - 1, 0, 100)
      }
      major = true
      text = `${nationName}周边魔瘴外溢，军队增加 ${formatNumber(armyGain)}，知识增加 ${formatNumber(knowledgeGain)}，邻近城池警戒上升。`
      publicText = `魔王城外的魔瘴变浓，邻近国家纷纷提高警戒。`
      break
    }
    default: {
      nation.stability = clamp(nation.stability + 1, 0, 100)
      text = `${nationName}完成了一次内部调整，稳定略有上升。`
      publicText = `${nationName}内部出现新的动向。`
    }
  }

  return { text, publicText, major }
}

function recordAiEventIntel(state, nationId, event, node, result) {
  // AI 事件不是全部公开：重大事件、魔王城事件、盟友/敌人/接壤国家的情报更容易被玩家看到。
  if (!state.aiIntel) state.aiIntel = {}
  if (!state.eventHistory) state.eventHistory = []
  const nationName = NATIONS[nationId]?.name || '未知势力'
  const title = `${nationName}：${event.name}`
  const intel = {
    id: cryptoId(),
    day: state.day,
    type: event.type,
    eventId: event.id,
    nationId,
    nodeId: node?.id,
    title,
    text: result.publicText || result.text,
    resultText: result.text,
    major: result.major,
    resolvedDay: state.day,
    choiceId: 'ai-auto',
    choiceLabel: '自动结算',
  }

  state.aiIntel[nationId] = intel
  state.eventHistory.unshift(intel)
  state.eventHistory = state.eventHistory.slice(0, 80)

  if (isAiIntelVisible(state, nationId, result.major)) {
    addLog(state, {
      type: result.major ? 'world' : 'intel',
      title,
      text: result.publicText || result.text,
      major: result.major,
    })
  }
}

function isAiIntelVisible(state, nationId, major) {
  if (major || nationId === 'M01') return true
  const player = state.nations[state.playerNationId]
  if (player.allies?.includes(nationId) || player.atWarWith?.includes(nationId)) return true
  if ((player.relations?.[nationId] || 0) >= 50) return true
  return sharesBorder(state, state.playerNationId, nationId)
}

function sharesBorder(state, a, b) {
  const aNodes = new Set(getOwnedNodes(state, a).map((node) => node.id))
  const bNodes = new Set(getOwnedNodes(state, b).map((node) => node.id))
  for (const nodeId of aNodes) {
    if (getNeighborIds(nodeId).some((neighborId) => bNodes.has(neighborId))) return true
  }
  return false
}

function ownedFoodBase(node) {
  return 400 + (node?.foodPotential || 40) * 10
}

function runAiStrategicTick(state) {
  // AI 不需要每天都做复杂决策：每 3/7 天处理发展，每 7 天再评估扩张，降低计算和日志噪音。
  const shouldDevelop = state.day % 3 === 0 || state.day % 7 === 0
  const shouldStrategize = state.day % 7 === 0
  if (!shouldDevelop && !shouldStrategize) return

  for (const nationId of Object.keys(state.nations)) {
    if (nationId === state.playerNationId || !state.nations[nationId].alive) continue
    const nation = state.nations[nationId]
    const owned = getOwnedNodes(state, nationId)
    if (!owned.length) continue

    if (shouldDevelop) runAiDevelopmentChoice(state, nationId)
    if (!shouldStrategize) continue

    if (nation.food < nation.population * 0.03) {
      nation.taxPolicy = 'low'
      nation.stability = clamp(nation.stability - 1, 0, 100)
    }

    if (nationId === 'M01' && (state.route === 'conquest' || state.day > 60)) {
      const targets = getAdjacentTargets(state, nationId).filter((node) => node.ownerId !== state.playerNationId)
      if (targets.length && Math.random() < 0.22) {
        const target = targets.sort((a, b) => a.defense + a.garrison / 100 - (b.defense + b.garrison / 100))[0]
        target.ownerId = 'M01'
        target.alert = clamp(target.alert + 15, 0, 100)
        addLog(state, {
          type: 'diplomacy',
          title: '魔王城扩张',
          text: `魔王城趁世界动荡吞并了${target.name}。周边国家警戒上升。`,
          major: true,
        })
      }
    }

    if (nationId !== 'M01' && state.route === 'conquest' && Math.random() < 0.12) {
      const targets = getAdjacentTargets(state, nationId).filter((node) => node.ownerId !== nationId)
      const target = chooseAiTarget(state, nationId, targets)
      if (target) resolveAiAttack(state, nationId, target.id)
    }

    if (nationId === 'M01' && (state.route === 'conquest' || state.day > 90) && Math.random() < 0.16) {
      const targets = getAdjacentTargets(state, nationId)
      const target = chooseAiTarget(state, nationId, targets)
      if (target) resolveAiAttack(state, nationId, target.id)
    }
  }
}

function runAiDevelopmentChoice(state, nationId) {
  // AI 的内政比较保守：先自动分配工人，再尝试研究，最后按国家偏好排队建设。
  const nation = state.nations[nationId]
  autoAssignAiWorkers(state, nationId)

  if (!nation.currentResearch) {
    const tech = Object.values(TECHNOLOGIES).find((item) => {
      if (nation.technologies.includes(item.id)) return false
      if ((item.requires || []).some((id) => !nation.technologies.includes(id))) return false
      return canAfford(nation, item.cost)
    })
    if (tech && Math.random() < 0.55) {
      spendCost(nation, tech.cost)
      nation.currentResearch = { techId: tech.id, remainingDays: tech.days, totalDays: tech.days }
    }
  }

  if ((nation.constructionQueue || []).length >= 2) return
  const preferred = getAiPreferredBuildings(nationId)
  for (const buildingId of preferred) {
    const building = BUILDINGS[buildingId]
    if (!building) continue
    if (!isUnlockedByTech(nation, building)) continue
    if ((nation.buildings[buildingId] || 0) >= getBuildingLevelCap(nation, building)) continue
    if (!canAfford(nation, building.cost)) continue
    if (getNationLandUsage(state, nationId).freeLand < building.land) continue
    spendCost(nation, building.cost)
    nation.constructionQueue.push({ id: cryptoId(), buildingId, remainingDays: building.days, totalDays: building.days })
    autoAssignAiWorkers(state, nationId)
    break
  }
}

function getAiPreferredBuildings(nationId) {
  if (nationId === 'N01') return ['farm', 'lumberCamp', 'market', 'academy', 'barracks', 'wall']
  if (nationId === 'N02') return ['farm', 'lumberCamp', 'academy', 'watchtower', 'market', 'barracks']
  if (nationId === 'N03') return ['farm', 'lumberCamp', 'housing', 'barracks', 'market', 'watchtower']
  if (nationId === 'N04') return ['farm', 'lumberCamp', 'mine', 'quarry', 'blacksmith', 'wall', 'barracks']
  if (nationId === 'N05') return ['farm', 'lumberCamp', 'academy', 'market', 'hospital', 'barracks', 'wall']
  return ['farm', 'lumberCamp', 'barracks', 'wall', 'mine', 'blacksmith']
}

function autoAssignAiWorkers(state, nationId) {
  // AI 工人分配遵循“缺粮优先农田，否则按国家偏好”的简单策略，避免 AI 国家资源停滞。
  if (nationId === state.playerNationId) return
  const nation = state.nations[nationId]
  if (!nation || !nation.alive) return
  ensureNationWorkforce(nation)

  for (const buildingId of Object.keys(nation.buildingWorkers)) {
    nation.buildingWorkers[buildingId] = 0
  }

  let available = Math.max(0, Number(nation.population || 0) - Number(nation.army || 0))
  const hasFoodPressure = nation.population > 0 && nation.food < nation.population * 0.25
  const order = [...new Set([...(hasFoodPressure ? ['farm'] : []), ...getAiPreferredBuildings(nationId), ...Object.keys(BUILDINGS)])]

  for (const buildingId of order) {
    if (available <= 0) break
    const capacity = getBuildingWorkerCapacity(nation, buildingId)
    if (!capacity) continue
    const ratio = hasFoodPressure && buildingId === 'farm' ? 1 : 0.75
    const assigned = Math.min(available, Math.ceil(capacity * ratio))
    nation.buildingWorkers[buildingId] = assigned
    available -= assigned
  }
}

function chooseAiTarget(state, attackerId, targets) {
  const attacker = state.nations[attackerId]
  if (!targets.length || attacker.warFatigue > 80 || attacker.stability < 35) return null
  const sorted = [...targets].sort((a, b) => {
    const aScore = a.defense + a.garrison / 90 + (a.capital ? 30 : 0) - a.strategicValue * 0.25
    const bScore = b.defense + b.garrison / 90 + (b.capital ? 30 : 0) - b.strategicValue * 0.25
    return aScore - bScore
  })
  const target = sorted[0]
  const attackerPower = getComprehensivePower(state, attackerId)
  const defenderPower = getComprehensivePower(state, target.ownerId)
  if (attackerId !== 'M01' && attackerPower < defenderPower * 0.9) return null
  return target
}

function resolveAiAttack(state, attackerId, targetNodeId) {
  const attacker = state.nations[attackerId]
  const target = state.nodes[targetNodeId]
  if (!attacker || !target || target.ownerId === attackerId) return
  const defender = state.nations[target.ownerId]
  const attackerPower = Math.max(1, getComprehensivePower(state, attackerId))
  const defenderPower = Math.max(1, target.garrison * (target.defense + 45))
  const diff = (attackerPower - defenderPower) / (attackerPower + defenderPower)
  const winChance = clamp(48 + diff * 70 + (attackerId === 'M01' ? 8 : 0), 18, 82)
  const victory = Math.random() * 100 <= winChance
  const attackerLoss = Math.round(attacker.army * randomFloat(0.03, 0.09))
  const defenderLoss = Math.round(target.garrison * randomFloat(0.16, 0.34))
  attacker.army = Math.max(0, attacker.army - attackerLoss)
  defender.army = Math.max(0, defender.army - defenderLoss)
  target.garrison = Math.max(0, target.garrison - defenderLoss)
  attacker.warFatigue = clamp(attacker.warFatigue + randomFloat(3, 8), 0, 100)
  defender.warFatigue = clamp(defender.warFatigue + randomFloat(5, 12), 0, 100)

  if (victory) {
    const oldOwner = target.ownerId
    target.ownerId = attackerId
    target.garrison = Math.max(120, Math.round(attackerLoss * 0.75))
    target.alert = clamp(target.alert + 12, 0, 100)
    handleAiCapitalFall(state, attackerId, oldOwner, target)
    addLog(state, {
      type: 'world',
      title: '世界战报',
      text: `${NATIONS[attackerId].name}攻占了${target.name}。旧主${NATIONS[oldOwner]?.name || '未知势力'}损失惨重。`,
      major: target.ownerId === state.playerNationId || oldOwner === state.playerNationId,
    })
  } else {
    target.alert = clamp(target.alert + 8, 0, 100)
    if (target.ownerId === state.playerNationId || attackerId === 'M01') {
      addLog(state, {
        type: 'world',
        title: '边境战报',
        text: `${NATIONS[attackerId].name}进攻${target.name}失败，守军暂时稳住了防线。`,
      })
    }
  }
}

function handleAiCapitalFall(state, attackerId, oldOwner, target) {
  const ownerConfig = NATIONS[oldOwner]
  if (!target.capital || !ownerConfig) return
  if (ownerConfig.revival && state.nations[oldOwner].faith >= 2000) return
  state.nations[oldOwner].alive = false
  for (const node of Object.values(state.nodes)) {
    if (node.ownerId === oldOwner) node.ownerId = attackerId
  }
  addLog(state, {
    type: 'world',
    title: `${ownerConfig.name}灭亡`,
    text: `${target.name}失守，${ownerConfig.name}被${NATIONS[attackerId].name}吞并。`,
    major: true,
  })
}

export function setRoute(state, route) {
  const next = cloneGameState(state)
  next.route = route
  if (route === 'demon') {
    formDemonAlliance(next)
    addLog(next, {
      type: 'diplomacy',
      title: '讨魔联盟成立',
      text: '五国代表缔结讨魔盟约。各国会互相援助，并优先对抗魔王城。',
      major: true,
    })
  } else if (route === 'conquest') {
    addLog(next, {
      type: 'diplomacy',
      title: '统一战争路线',
      text: '你选择优先进攻大陆国家。讨魔联盟不会成立，各国会开始互相结盟、背叛或扩张，魔王城也将更快行动。',
      major: true,
    })
  }
  return next
}

function formDemonAlliance(state) {
  const allianceMembers = Object.keys(state.nations).filter((id) => id !== 'M01' && state.nations[id]?.alive)
  for (const nationId of allianceMembers) {
    const nation = state.nations[nationId]
    nation.allies = [...new Set([...(nation.allies || []), ...allianceMembers.filter((id) => id !== nationId)])]
    for (const allyId of allianceMembers) {
      if (allyId === nationId) continue
      nation.relations[allyId] = clamp(Math.max(nation.relations[allyId] || 0, 65), -100, 100)
    }
  }
}

export function getNationLandUsage(state, nationId) {
  const nation = state.nations[nationId]
  const nodes = getOwnedNodes(state, nationId)
  const techEffects = getTechEffects(nation)
  const potentialLand = nodes.reduce((sum, node) => sum + node.land, 0)
  const unlockedRatio = clamp(BASE_USABLE_LAND_RATIO + (techEffects.landAccess || 0), BASE_USABLE_LAND_RATIO, 1)
  const rawUnlockedLand = Math.max(MIN_STARTING_USABLE_LAND, Math.round(potentialLand * unlockedRatio))
  const totalLand = Math.min(potentialLand, Math.round(rawUnlockedLand * (1 + (techEffects.landEfficiency || 0))))
  const usedByBuildings = Object.entries(nation.buildings || {}).reduce((sum, [buildingId, count]) => {
    return sum + (BUILDINGS[buildingId]?.land || 0) * count
  }, 0)
  const queued = (nation.constructionQueue || []).reduce((sum, item) => sum + (BUILDINGS[item.buildingId]?.land || 0), 0)
  return {
    totalLand,
    potentialLand,
    lockedLand: Math.max(0, potentialLand - totalLand),
    unlockedRatio: Number(unlockedRatio.toFixed(2)),
    usedLand: usedByBuildings + queued,
    freeLand: totalLand - usedByBuildings - queued,
  }
}

export function getNationDevelopmentLimits(nation) {
  const techEffects = getTechEffects(nation)
  return {
    buildingLevelCap: clamp(BASE_BUILDING_LEVEL_CAP + Math.round(techEffects.buildingLevelCap || 0), 1, 5),
  }
}

export function getBuildingLevelCap(nation, building) {
  if (!building) return 0
  return Math.min(building.maxLevel || 0, getNationDevelopmentLimits(nation).buildingLevelCap)
}

export function canAfford(nation, cost = {}) {
  return Object.entries(cost).every(([key, amount]) => Number(nation[key] || 0) >= amount)
}

export function getMissingTechIds(nation, item = {}) {
  return (item.requiresTech || []).filter((id) => !nation?.technologies?.includes(id))
}

export function getMissingTechNames(nation, item = {}) {
  return getMissingTechIds(nation, item).map((id) => TECHNOLOGIES[id]?.name || id)
}

export function isUnlockedByTech(nation, item = {}) {
  return getMissingTechIds(nation, item).length === 0
}

function requirementText(nation, item = {}) {
  const names = getMissingTechNames(nation, item)
  return names.length ? `需要先完成：${names.join('、')}。` : ''
}

function validateFormationUnlocks(state) {
  const nation = state.nations[state.playerNationId]
  const formation = FORMATIONS[state.formation.formationId] || FORMATIONS.balanced
  if (!isUnlockedByTech(nation, formation)) {
    return `阵型「${formation.name}」尚未解锁，${requirementText(nation, formation)}`
  }

  for (const line of ['front', 'middle', 'back']) {
    const slot = state.formation[line]
    const unit = UNITS[slot.unitId]
    const weapon = EQUIPMENT[slot.weapon] || EQUIPMENT.standard
    const armor = EQUIPMENT[slot.armor] || EQUIPMENT.standard
    if (!isUnlockedByTech(nation, unit)) return `兵种「${unit?.name || slot.unitId}」尚未解锁，${requirementText(nation, unit)}`
    if (!isUnlockedByTech(nation, weapon)) return `武器「${weapon.name}」尚未解锁，${requirementText(nation, weapon)}`
    if (!isUnlockedByTech(nation, armor)) return `护甲「${armor.name}」尚未解锁，${requirementText(nation, armor)}`
  }

  return ''
}

export function startConstruction(state, buildingId) {
  // 玩家开始建设：校验科技、等级上限、土地、资源，然后加入建设队列。
  const next = cloneGameState(state)
  const nation = next.nations[next.playerNationId]
  const building = BUILDINGS[buildingId]
  const land = getNationLandUsage(next, next.playerNationId)
  if (!building) return next
  if (!isUnlockedByTech(nation, building)) {
    addLog(next, { type: 'build', title: '建设未解锁', text: `${building.name}尚未解锁，${requirementText(nation, building)}` })
    return next
  }
  if ((nation.buildings[buildingId] || 0) >= building.maxLevel) {
    addLog(next, { type: 'build', title: '无法建造', text: `${building.name}已经达到当前上限。` })
    return next
  }
  const levelCap = getBuildingLevelCap(nation, building)
  if ((nation.buildings[buildingId] || 0) >= levelCap) {
    addLog(next, {
      type: 'build',
      title: '发展上限不足',
      text: `${building.name}当前最多建设到 Lv.${levelCap}。继续研究内政开发、城市规划或行省治理后，才能提高上限。`,
    })
    return next
  }
  if (land.freeLand < building.land) {
    addLog(next, { type: 'build', title: '土地不足', text: `剩余土地不足，无法建造${building.name}。` })
    return next
  }
  if (!canAfford(nation, building.cost)) {
    addLog(next, { type: 'build', title: '资源不足', text: `当前资源不足，无法开工${building.name}。` })
    return next
  }
  spendCost(nation, building.cost)
  nation.constructionQueue.push({
    id: cryptoId(),
    buildingId,
    remainingDays: building.days,
    totalDays: building.days,
  })
  addLog(next, {
    type: 'build',
    title: '开始建设',
    text: `${building.name}已经开工，预计 ${building.days} 天后完成。`,
  })
  return next
}

export function startResearch(state, techId) {
  // 玩家开始研究：一次只能有一个当前研究，研究完成时在每日推进里写入 technologies。
  const next = cloneGameState(state)
  const nation = next.nations[next.playerNationId]
  const tech = TECHNOLOGIES[techId]
  if (!tech) return next
  if (nation.technologies.includes(techId)) {
    addLog(next, { type: 'tech', title: '无需研究', text: `${tech.name}已经完成。` })
    return next
  }
  if (nation.currentResearch) {
    addLog(next, { type: 'tech', title: '已有研究', text: `当前正在研究${TECHNOLOGIES[nation.currentResearch.techId].name}。` })
    return next
  }
  const missing = (tech.requires || []).filter((id) => !nation.technologies.includes(id))
  if (missing.length) {
    addLog(next, { type: 'tech', title: '前置不足', text: `${tech.name}需要先完成：${missing.map((id) => TECHNOLOGIES[id].name).join('、')}。` })
    return next
  }
  if (!canAfford(nation, tech.cost)) {
    addLog(next, { type: 'tech', title: '资源不足', text: `当前资源不足，无法研究${tech.name}。` })
    return next
  }
  spendCost(nation, tech.cost)
  nation.currentResearch = {
    techId,
    remainingDays: tech.days,
    totalDays: tech.days,
  }
  addLog(next, {
    type: 'tech',
    title: '开始研究',
    text: `${tech.name}已经立项，预计 ${tech.days} 天后完成。`,
  })
  return next
}

export function performNationalAction(state, actionId, targetNodeId = null) {
  // 国家行动是“内政按钮”的统一入口，例如开垦、征兵、侦察等；效果由 NATIONAL_ACTIONS 定义。
  const next = cloneGameState(state)
  const nation = next.nations[next.playerNationId]
  const action = NATIONAL_ACTIONS[actionId]
  if (!action) return next
  if (action.nationOnly && action.nationOnly !== next.playerNationId) {
    addLog(next, { type: 'policy', title: '无法执行', text: `${action.name}是特定国家能力。` })
    return next
  }
  if (!isUnlockedByTech(nation, action)) {
    addLog(next, { type: 'policy', title: '行动未解锁', text: `${action.name}尚未解锁，${requirementText(nation, action)}` })
    return next
  }
  if ((nation.actionCooldowns[actionId] || 0) > 0) {
    addLog(next, { type: 'policy', title: '尚未冷却', text: `${action.name}还需要 ${nation.actionCooldowns[actionId]} 天才能再次执行。` })
    return next
  }
  if (!canAfford(nation, action.cost)) {
    addLog(next, { type: 'policy', title: '资源不足', text: `当前资源不足，无法执行${action.name}。` })
    return next
  }
  spendCost(nation, action.cost)
  nation.actionCooldowns[actionId] = action.cooldown

  if (actionId === 'recruit') {
    const usage = getPopulationUsage(next, next.playerNationId)
    const amount = Math.min(Math.round(nation.population * 0.025), usage.idle)
    nation.army += amount
    nation.happiness = clamp(nation.happiness - 2, 0, 100)
    nation.warFatigue = clamp(nation.warFatigue + 3, 0, 100)
    addLog(next, { type: 'policy', title: '临时征兵', text: `征召了 ${formatNumber(amount)} 名士兵，但民众压力与战争疲劳上升。` })
  }
  if (actionId === 'train') {
    nation.morale = clamp(nation.morale + 8, 0, 100)
    addLog(next, { type: 'policy', title: '整军训练', text: '军队士气提高，接下来几场战斗会更稳。' })
  }
  if (actionId === 'festival') {
    nation.happiness = clamp(nation.happiness + 7, 0, 100)
    nation.stability = clamp(nation.stability + 5, 0, 100)
    addLog(next, { type: 'policy', title: '安民庆典', text: '庆典暂时抚平了民怨，幸福与稳定上升。' })
  }
  if (actionId === 'scout') {
    const target = targetNodeId ? next.nodes[targetNodeId] : next.nodes[next.selectedTargetId]
    if (target && target.ownerId !== next.playerNationId) {
      const techEffects = getTechEffects(nation)
      const reduce = 8 + Math.round((techEffects.intelligence || 0) / 3)
      target.alert = clamp(target.alert - reduce, 0, 100)
      addLog(next, { type: 'policy', title: '边境侦察', text: `侦察队摸清了${target.name}的巡逻规律，目标警戒降低 ${reduce}。` })
    } else {
      addLog(next, { type: 'policy', title: '没有目标', text: '请先选择一个相邻敌方节点。' })
    }
  }
  if (actionId === 'pray') {
    nation.blessingDays = 8
    nation.morale = clamp(nation.morale + 10, 0, 100)
    nation.stability = clamp(nation.stability + 4, 0, 100)
    addLog(next, { type: 'policy', title: '信仰赐福', text: '全国进入赐福状态，接下来 8 天产出、士气与战斗表现提高。', major: true })
  }
  return next
}

export function performDiplomacyAction(state, targetNationId, actionId) {
  // 外交动作只改变外交关系/联盟/敌对等状态，不直接改地图归属。
  const next = cloneGameState(state)
  const player = next.nations[next.playerNationId]
  const target = next.nations[targetNationId]
  const action = DIPLOMACY_ACTIONS[actionId]
  if (!target || !action || targetNationId === next.playerNationId) return next
  if (!canAfford(player, action.cost)) {
    addLog(next, { type: 'diplomacy', title: '资源不足', text: `当前资源不足，无法执行${action.name}。` })
    return next
  }
  spendCost(player, action.cost)

  if (actionId === 'improve') {
    changeRelation(next, next.playerNationId, targetNationId, 10)
    player.tradeFocus = [...new Set([...(player.tradeFocus || []), targetNationId])]
    addLog(next, { type: 'diplomacy', title: '积极交易', text: `我国与${NATIONS[targetNationId].name}的贸易升温，关系提高。` })
  }
  if (actionId === 'embargo') {
    changeRelation(next, next.playerNationId, targetNationId, -18)
    player.embargoes = [...new Set([...(player.embargoes || []), targetNationId])]
    addLog(next, { type: 'diplomacy', title: '禁止交易', text: `我国宣布限制与${NATIONS[targetNationId].name}交易，双方关系恶化。` })
  }
  if (actionId === 'alliance') {
    const relation = player.relations[targetNationId] || 0
    const pressure = getCommonThreatPressure(next, targetNationId)
    if (relation + pressure >= 70) {
      player.allies = [...new Set([...player.allies, targetNationId])]
      target.allies = [...new Set([...target.allies, next.playerNationId])]
      changeRelation(next, next.playerNationId, targetNationId, 12)
      addLog(next, { type: 'diplomacy', title: '结盟成功', text: `${NATIONS[targetNationId].name}接受了同盟提议。`, major: true })
    } else {
      changeRelation(next, next.playerNationId, targetNationId, -4)
      addLog(next, { type: 'diplomacy', title: '结盟被拒', text: `${NATIONS[targetNationId].name}认为现在还不是结盟的时候。` })
    }
  }
  if (actionId === 'aid') {
    if (!player.allies.includes(targetNationId)) {
      addLog(next, { type: 'diplomacy', title: '请求失败', text: '只有盟友才会认真考虑援助请求。' })
    } else {
      const food = randomInt(180, 420)
      const gold = randomInt(60, 150)
      player.food += food
      player.gold += gold
      changeRelation(next, next.playerNationId, targetNationId, -5)
      addLog(next, { type: 'diplomacy', title: '盟友援助', text: `${NATIONS[targetNationId].name}提供了粮食 ${formatNumber(food)}、金币 ${formatNumber(gold)}。` })
    }
  }
  return next
}

function spendCost(nation, cost = {}) {
  for (const [key, amount] of Object.entries(cost)) {
    nation[key] = Math.max(0, Number(nation[key] || 0) - amount)
  }
}

function changeRelation(state, a, b, delta) {
  state.nations[a].relations[b] = clamp((state.nations[a].relations[b] || 0) + delta, -100, 100)
  state.nations[b].relations[a] = clamp((state.nations[b].relations[a] || 0) + delta, -100, 100)
}

function getCommonThreatPressure(state, nationId) {
  const demonNodes = getOwnedNodes(state, 'M01')
  const adjacentToDemon = demonNodes.some((node) => getNeighborIds(node.id).some((id) => state.nodes[id]?.ownerId === nationId))
  return adjacentToDemon || state.route === 'demon' ? 25 : 0
}

export function updatePolicy(state, policyType, value) {
  const next = cloneGameState(state)
  const player = next.nations[next.playerNationId]
  if (policyType === 'taxPolicy') player.taxPolicy = value
  return next
}

export function updateBuildingWorkers(state, buildingId, value) {
  const next = cloneGameState(state)
  const player = next.nations[next.playerNationId]
  ensureNationWorkforce(player)
  const nextValue = Math.max(0, Math.round(Number(value || 0)))
  const capacity = getBuildingWorkerCapacity(player, buildingId)
  const otherWorkers = Object.entries(player.buildingWorkers)
    .filter(([id]) => id !== buildingId)
    .reduce((sum, [, amount]) => sum + Math.max(0, Number(amount || 0)), 0)
  const maxByPopulation = Math.max(0, Number(player.population || 0) - Number(player.army || 0) - otherWorkers)
  player.buildingWorkers[buildingId] = clamp(nextValue, 0, Math.min(capacity, maxByPopulation))
  return next
}

export function updateFormation(state, path, value) {
  // 编队更新支持 front.unitId 这类路径写法，方便前端每个输入框只提交一个字段。
  const next = cloneGameState(state)
  const [line, key] = path.split('.')
  const nation = next.nations[next.playerNationId]
  const item = key === 'unitId' ? UNITS[value] : key === 'weapon' || key === 'armor' ? EQUIPMENT[value] : null
  if (item && !isUnlockedByTech(nation, item)) {
    addLog(next, {
      type: 'battle',
      title: '编成未解锁',
      text: `${item.name}尚未解锁，${requirementText(nation, item)}`,
    })
    return next
  }
  next.formation[line][key] = key === 'soldiers' ? Number(value) : value
  return next
}

export function updateFormationType(state, formationId) {
  const next = cloneGameState(state)
  const nation = next.nations[next.playerNationId]
  const formation = FORMATIONS[formationId]
  if (formation && !isUnlockedByTech(nation, formation)) {
    addLog(next, {
      type: 'battle',
      title: '阵型未解锁',
      text: `${formation.name}尚未解锁，${requirementText(nation, formation)}`,
    })
    return next
  }
  next.formation.formationId = formationId
  return next
}

export function resolvePlayerAttack(state, targetNodeId, attackMode = 'declare') {
  // 玩家战争总入口：决定路线、校验编队和兵力、计算胜率/伤亡、处理占领和灭国。
  const next = cloneGameState(state)
  const target = next.nodes[targetNodeId]
  if (!target || target.ownerId === next.playerNationId) return next
  const lockReason = getAttackLockReason(next, targetNodeId)
  if (lockReason) {
    addLog(next, {
      type: 'battle',
      title: '无法进攻',
      text: lockReason,
      major: false,
    })
    return next
  }

  if (!next.route) {
    next.route = target.ownerId === 'M01' ? 'demon' : 'conquest'
    if (next.route === 'demon') {
      formDemonAlliance(next)
      addLog(next, {
        type: 'diplomacy',
        title: '讨魔路线开启',
        text: '你决定优先进攻魔王城，讨魔联盟自动成立。',
        major: true,
      })
    } else {
      addLog(next, {
        type: 'diplomacy',
        title: '联盟破裂的前奏',
        text: `你决定进攻${NATIONS[target.ownerId]?.name || '其他国家'}，各国将重新评估同盟与敌对关系。`,
        major: true,
      })
    }
  }

  const attacker = next.nations[next.playerNationId]
  const defender = next.nations[target.ownerId]
  const lockedReason = validateFormationUnlocks(next)
  if (lockedReason) {
    addLog(next, {
      type: 'battle',
      title: '军队编成不可用',
      text: lockedReason,
      major: false,
    })
    return next
  }
  const totalSent =
    next.formation.front.soldiers + next.formation.middle.soldiers + next.formation.back.soldiers + (next.formation.reserve || 0)

  if (totalSent > attacker.army) {
    addLog(next, {
      type: 'battle',
      title: '兵力不足',
      text: `当前编成需要 ${formatNumber(totalSent)} 人，但国家可用总兵力只有 ${formatNumber(attacker.army)}。`,
      major: false,
    })
    return next
  }

  const surprise = getSurpriseState(next, targetNodeId)
  const finalMode = attackMode === 'surprise' && surprise.mode === 'surprise' ? 'surprise' : 'declare'
  const result = calculateBattle(next, target, finalMode)
  const roll = Math.random() * 100
  const victory = roll <= result.winChance

  const attackerLoss = Math.round(totalSent * result.attackerCasualtyRate)
  const defenderLoss = Math.round(target.garrison * result.defenderCasualtyRate)
  attacker.army = Math.max(0, attacker.army - attackerLoss)
  defender.army = Math.max(0, defender.army - defenderLoss)
  target.garrison = Math.max(0, target.garrison - defenderLoss)
  attacker.warFatigue = clamp(attacker.warFatigue + result.attackerFatigue, 0, 100)
  defender.warFatigue = clamp(defender.warFatigue + result.defenderFatigue, 0, 100)
  target.alert = clamp(target.alert + (finalMode === 'surprise' ? 22 : 12), 0, 100)

  let rewardText = '无'
  if (victory) {
    const oldOwner = target.ownerId
    const goldGain = Math.round(target.strategicValue * randomFloat(1.8, 4.5))
    const foodGain = Math.round(target.foodPotential * randomFloat(4, 10))
    const oreGain = Math.round(target.orePotential * randomFloat(1.5, 4.5))
    attacker.gold += goldGain
    attacker.food += foodGain
    attacker.ore = (attacker.ore || 0) + oreGain
    target.ownerId = next.playerNationId
    target.garrison = Math.max(80, Math.round(totalSent * 0.18))
    target.alert = clamp(target.alert + 15, 0, 100)
    rewardText = `获得金币 ${formatNumber(goldGain)}、粮食 ${formatNumber(foodGain)}、矿物 ${formatNumber(oreGain)}，占领${target.name}。`
    handleCapitalFall(next, oldOwner, target)
  } else {
    attacker.morale = clamp(attacker.morale - 4, 0, 100)
    defender.morale = clamp(defender.morale + 3, 0, 100)
  }

  addLog(next, {
    type: 'battle',
    title: `${target.name}之战：${victory ? '胜利' : '失败'}`,
    text: [
      `开战方式：${finalMode === 'surprise' ? '偷袭成功' : '正面宣战'}。`,
      `胜率 ${Math.round(result.winChance)}%，掷骰 ${Math.round(roll)}。`,
      `三线战况：前排${result.lineSummary.front}，中军${result.lineSummary.middle}，后排${result.lineSummary.back}。`,
      result.allianceSupport?.allyCount
        ? `联盟支援：${result.allianceSupport.allyCount} 国响应，提供约 ${formatNumber(result.allianceSupport.supportPower)} 支援国力，胜率 +${result.allianceSupport.winBonus}%。`
        : '',
      `伤亡统计：我方损失 ${formatNumber(attackerLoss)}，敌方损失 ${formatNumber(defenderLoss)}。`,
      `战争疲劳：我国 +${result.attackerFatigue.toFixed(1)}，敌国 +${result.defenderFatigue.toFixed(1)}。`,
      `奖励/后续：${victory ? rewardText : '进攻被击退，目标警戒提高。'}`,
    ].filter(Boolean).join('\n'),
    major: true,
  })

  checkGameOver(next)
  return next
}

function calculateBattle(state, target, mode) {
  // 战斗计算分三线：前排/中军/后排分别算战力，再汇总成胜率、伤亡率和战报描述。
  const formation = FORMATIONS[state.formation.formationId] || FORMATIONS.balanced
  const attacker = state.nations[state.playerNationId]
  const defender = state.nations[target.ownerId]

  const lines = ['front', 'middle', 'back']
  const linePower = {}
  const lineSummary = {}

  for (const line of lines) {
    const slot = state.formation[line]
    const unit = UNITS[slot.unitId]
    const weapon = EQUIPMENT[slot.weapon] || EQUIPMENT.standard
    const armor = EQUIPMENT[slot.armor] || EQUIPMENT.standard
    const lineFactor = formation[line]
    const moraleFactor = 0.7 + attacker.morale / 100 * 0.6
    const fatigueFactor = 1 - attacker.warFatigue / 200
    const terrainFactor = getTerrainFactor(unit, target.terrain, true)
    linePower[line] = slot.soldiers * ((unit.attack + unit.defense) / 2) * weapon.attackFactor * armor.defenseFactor * lineFactor * moraleFactor * fatigueFactor * terrainFactor
  }

  const effectiveGarrison = Math.max(
    220,
    target.garrison,
    target.strategicValue * 12,
    target.capital ? target.strategicValue * 16 : 0,
  )
  const fortificationFactor = 1 + target.defense / 180 + (target.capital ? 0.18 : 0)
  const terrainDefenseFactor = target.terrain === '魔域' ? 1.18 : ['山地', '地下', '森林'].includes(target.terrain) ? 1.08 : 1
  const defenderBase =
    effectiveGarrison *
    (48 + target.defense * 0.9) *
    (0.75 + defender.morale / 100 * 0.55) *
    (1 - defender.warFatigue / 240) *
    fortificationFactor *
    terrainDefenseFactor
  const defenderLine = {
    front: defenderBase * 0.44,
    middle: defenderBase * 0.28,
    back: defenderBase * 0.28,
  }

  for (const line of lines) {
    const ratio = linePower[line] / Math.max(1, defenderLine[line])
    lineSummary[line] = ratio > 1.25 ? '突破' : ratio > 0.9 ? '僵持' : '受挫'
  }

  const attackerPower = linePower.front + linePower.middle + linePower.back
  const defenderPower = defenderLine.front + defenderLine.middle + defenderLine.back
  const diff = (attackerPower - defenderPower) / Math.max(1, attackerPower + defenderPower)
  const surpriseBonus = mode === 'surprise' ? 12 : 0
  const siegeBonus = state.formation.formationId === 'siege' ? 6 : 0
  const faithBonus = state.playerNationId === 'N05' && target.ownerId === 'M01' ? 10 : 0
  const allianceSupport = getDemonAllianceBattleSupport(state, target)
  const demonPenalty = target.ownerId === 'M01' ? 8 : 0
  const capitalPenalty = target.capital ? 5 : 0
  const winChance = clamp(
    44 + diff * 54 + surpriseBonus + siegeBonus + faithBonus + allianceSupport.winBonus - demonPenalty - capitalPenalty,
    GAME_RULES.minWinChance,
    GAME_RULES.maxWinChance,
  )

  const advantage = clamp(diff, -0.45, 0.45)
  const defensePressure = clamp(target.defense / 260 + (target.capital ? 0.04 : 0), 0, 0.45)
  const attackerCasualtyRate = clamp(
    (0.18 + defensePressure - advantage * 0.1) *
      formation.casualty *
      (mode === 'surprise' ? 0.9 : 1) *
      (1 - allianceSupport.casualtyReduction),
    0.08,
    0.38,
  )
  const defenderCasualtyRate = clamp(0.18 + advantage * 0.15 + (mode === 'surprise' ? 0.05 : 0), 0.08, 0.42)
  const attackerFatigue = clamp(attackerCasualtyRate * 42 + (mode === 'surprise' ? 3 : 6), 4, 24)
  const defenderFatigue = clamp(defenderCasualtyRate * 34 + (target.capital ? 7 : 3), 3, 22)

  return {
    winChance,
    attackerCasualtyRate,
    defenderCasualtyRate,
    attackerFatigue,
    defenderFatigue,
    lineSummary,
    allianceSupport,
  }
}

function getDemonAllianceBattleSupport(state, target) {
  // 讨魔路线下，攻击魔王城时联盟国提供胜率和减伤支援；这就是“联盟存在感”的主要数值来源。
  if (state.route !== 'demon' || target.ownerId !== 'M01') return { allyCount: 0, supportPower: 0, winBonus: 0, casualtyReduction: 0 }
  const player = state.nations[state.playerNationId]
  const allies = (player.allies || []).filter((id) => id !== state.playerNationId && id !== 'M01' && state.nations[id]?.alive)
  const supportPower = allies.reduce((sum, id) => sum + getComprehensivePower(state, id), 0)
  return {
    allyCount: allies.length,
    supportPower,
    winBonus: clamp(Math.round(supportPower / 360), 0, 22),
    casualtyReduction: clamp(supportPower / 70000, 0, 0.16),
  }
}

function getTerrainFactor(unit, terrain, attacking) {
  if (!unit) return 1
  if (unit.type.includes('骑') && ['山地', '地下', '森林'].includes(terrain)) return attacking ? 0.82 : 0.9
  if (unit.type.includes('矮人') && ['山地', '地下'].includes(terrain)) return 1.15
  if (unit.name.includes('森林') && terrain === '森林') return 1.18
  if (unit.type.includes('攻城') && terrain === '魔域') return 1.08
  return 1
}

function handleCapitalFall(state, oldOwner, target) {
  // 首都失守通常灭国；带 revival 机制的宗教国等可以在满足条件时延缓灭亡。
  const ownerConfig = NATIONS[oldOwner]
  if (!target.capital || !ownerConfig) return

  if (ownerConfig.revival && state.nations[oldOwner].faith >= 2000) {
    state.nations[oldOwner].alive = true
    addLog(state, {
      type: 'diplomacy',
      title: '流亡圣座',
      text: `${ownerConfig.name}首都失守，但信徒网络仍在。只要满足复国条件，它不会立刻灭亡。`,
      major: true,
    })
    return
  }

  state.nations[oldOwner].alive = false
  for (const node of Object.values(state.nodes)) {
    if (node.ownerId === oldOwner) node.ownerId = state.playerNationId
  }

  addLog(state, {
    type: 'diplomacy',
    title: `${ownerConfig.name}灭亡`,
    text: `${target.name}失守，${ownerConfig.name}失去首都并被吞并。`,
    major: true,
  })
}

function checkGameOver(state) {
  const player = state.nations[state.playerNationId]
  const playerNodes = getOwnedNodes(state, state.playerNationId)
  if (!playerNodes.length || !player.alive) {
    state.gameOver = {
      type: 'defeat',
      title: '故国余烬',
      text: '你的国家已经失去全部领土，统一之路到此结束。',
    }
    return
  }

  const independentEnemies = Object.values(state.nodes).filter((node) => node.ownerId !== state.playerNationId)
  if (!independentEnemies.length) {
    state.gameOver = {
      type: 'victory',
      title: '天下归一',
      text: '所有主要领土已经归于你的旗帜之下，世界第一次被同一秩序统合。',
    }
  }
}

export function addLog(state, log) {
  state.logs.unshift({
    id: cryptoId(),
    day: state.day,
    major: false,
    ...log,
  })
  state.logs = state.logs.slice(0, 80)
}

export function getNationResource(state, nationId, key) {
  return Number(state.nations[nationId]?.[key] || 0)
}

export function getComprehensivePower(state, nationId) {
  // 综合国力用于路线解锁、外交判断、AI 是否敢进攻等，不是单纯军力。
  const nation = state.nations[nationId]
  const nodes = getOwnedNodes(state, nationId)
  if (!nation) return 0
  const faithScore = (nation.faith || 0) * 0.35
  const diplomacyScore = (nation.diplomacy || 0) * 2
  const moraleScore = (nation.morale || 0) * 2
  const demonThreatScore =
    nationId === 'M01'
      ? (nation.army || 0) * 0.32 +
        nodes.reduce((sum, node) => sum + (node.garrison || 0) * 0.12 + (node.defense || 0) * 4 + (node.strategicValue || 0) * 5, 0) +
        (nation.ore || 0) * 0.1 +
        (nation.stone || 0) * 0.05 +
        900
      : 0
  return Math.round(
    (nation.population || 0) / 1000 * 10 +
      (nation.army || 0) / 100 * 1.5 +
      (nation.gold || 0) * 0.08 +
      (nation.knowledge || 0) * 0.5 +
      nodes.length * 120 +
      faithScore +
      diplomacyScore +
      moraleScore +
      demonThreatScore +
      (nation.stability || 0) * 5 -
      (nation.warFatigue || 0) * 4,
  )
}

function average(values) {
  const clean = values.filter((value) => Number.isFinite(value))
  return clean.length ? clean.reduce((sum, value) => sum + value, 0) / clean.length : 0
}

function randomInt(min, max) {
  return Math.floor(Math.random() * (max - min + 1)) + min
}

function randomFloat(min, max) {
  return Math.random() * (max - min) + min
}

function cryptoId() {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID()
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`
}
