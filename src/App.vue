<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import EventModal from './components/EventModal.vue'
import GameSidebar from './components/GameSidebar.vue'
import GameTopbar from './components/GameTopbar.vue'
import ResourceBoard from './components/ResourceBoard.vue'
import StartScreen from './components/StartScreen.vue'
import { DIFFICULTIES, GAME_RULES, NATIONS } from './data/gameData'
import ArmyPage from './pages/ArmyPage.vue'
import BuildPage from './pages/BuildPage.vue'
import EventsPage from './pages/EventsPage.vue'
import ExternalPage from './pages/ExternalPage.vue'
import TechPage from './pages/TechPage.vue'
import * as gameApi from './services/gameApi'
import { canAttackNode } from './utils/gameEngine'

const state = ref(null)
const currentGameId = ref('')
const selectedNationId = ref('N01')
const selectedDifficultyId = ref('standard')
const loadedSaveExists = ref(false)
const activePage = ref('build')
const serverError = ref('')
const syncing = ref(false)
const actionMessage = ref('')
let tickTimer = null
let autoSaveTimer = null

const gamePages = [
  { id: 'build', label: '城市建设', hint: '税率、人口、建筑升级' },
  { id: 'tech', label: '科技研究', hint: '研究项目与已完成科技' },
  { id: 'army', label: '军队建设', hint: '编队、装备、征兵训练' },
  { id: 'external', label: '对外行动', hint: '地图、战争、外交' },
  { id: 'events', label: '事件记录', hint: '事件、战报、系统日志' },
]

const selectableNations = computed(() => Object.values(NATIONS).filter((nation) => nation.selectable))
const playerNation = computed(() => (state.value ? NATIONS[state.value.playerNationId] : null))
const player = computed(() => (state.value ? state.value.nations[state.value.playerNationId] : null))
const selectedTarget = computed(() => (state.value?.selectedTargetId ? state.value.nodes[state.value.selectedTargetId] : null))
const pendingEventNode = computed(() => {
  if (!state.value?.pendingEvent) return null
  return state.value.nodes[state.value.pendingEvent.nodeId]
})

onMounted(() => {
  refreshSaveStatus()
  autoSaveTimer = window.setInterval(() => {
    if (state.value) persistState()
  }, GAME_RULES.autoSaveIntervalMs)
})

onBeforeUnmount(() => {
  if (tickTimer) window.clearInterval(tickTimer)
  if (autoSaveTimer) window.clearInterval(autoSaveTimer)
})

watch(
  () => [state.value?.paused, state.value?.speed, state.value?.gameOver, state.value?.pendingEvent?.id],
  () => {
    if (tickTimer) window.clearInterval(tickTimer)
    tickTimer = null
    if (!state.value || state.value.paused || state.value.gameOver || state.value.pendingEvent) return
    tickTimer = window.setInterval(() => {
      nextDay(1)
    }, (GAME_RULES.secondsPerGameDay * 1000) / state.value.speed)
  },
)

watch(
  () => state.value?.pendingEvent?.id,
  (eventId) => {
    if (eventId && state.value?.pauseOnMajorEvent) {
      state.value.paused = true
      persistState()
    }
  },
)

async function refreshSaveStatus() {
  await withServerError(async () => {
    const activeId = gameApi.getActiveGameId()
    if (activeId) {
      try {
        await gameApi.getGame(activeId)
        currentGameId.value = activeId
        loadedSaveExists.value = true
        return
      } catch {
        gameApi.setActiveGameId('')
      }
    }

    const games = await gameApi.listGames()
    loadedSaveExists.value = games.length > 0
    currentGameId.value = games[0]?.id || ''
    if (currentGameId.value) gameApi.setActiveGameId(currentGameId.value)
  })
}

function commitGame(game) {
  if (!game) return
  currentGameId.value = game.id
  gameApi.setActiveGameId(game.id)
  state.value = game.state
  loadedSaveExists.value = true
}

async function persistState() {
  if (!state.value || !currentGameId.value || syncing.value) return
  await withServerError(async () => {
    const game = await gameApi.replaceGameState(currentGameId.value, state.value)
    commitGame(game)
  })
}

async function startGame() {
  await runServerAction(async () => {
    const game = await gameApi.createGame({
      playerNationId: selectedNationId.value,
      difficultyId: selectedDifficultyId.value,
      name: `${NATIONS[selectedNationId.value].name} · ${DIFFICULTIES[selectedDifficultyId.value].name}`,
    })
    commitGame(game)
    activePage.value = 'build'
  })
}

async function continueGame() {
  await runServerAction(async () => {
    let gameId = currentGameId.value || gameApi.getActiveGameId()
    if (!gameId) {
      const games = await gameApi.listGames()
      gameId = games[0]?.id || ''
    }
    if (!gameId) return
    const game = await gameApi.getGame(gameId)
    commitGame(game)
    activePage.value = 'build'
  })
}

async function resetSave() {
  await runServerAction(async () => {
    const gameId = currentGameId.value || gameApi.getActiveGameId()
    if (gameId) await gameApi.deleteGame(gameId)
    state.value = null
    currentGameId.value = ''
    gameApi.setActiveGameId('')
    await refreshSaveStatus()
  })
}

function setPaused(paused) {
  state.value.paused = paused
  persistState()
}

function setSpeed(speed) {
  state.value.speed = speed
  persistState()
}

async function nextDay(days = 1) {
  if (!currentGameId.value) return
  if (state.value?.pendingEvent) {
    serverError.value = '当前有待处理事件，请先处理事件后再推进时间。'
    return
  }
  await runServerAction(async () => {
    const game = await gameApi.advanceDays(currentGameId.value, days)
    commitGame(game)
  }, `正在推进 ${days} 天并结算事件...`)
}

function selectNode(nodeId) {
  state.value.selectedNodeId = nodeId
  if (state.value.nodes[nodeId]?.ownerId !== state.value.playerNationId && canAttackNode(state.value, nodeId)) {
    state.value.selectedTargetId = nodeId
  }
  persistState()
}

function selectTarget(nodeId) {
  state.value.selectedTargetId = nodeId
  state.value.selectedNodeId = nodeId
  persistState()
}

async function manualSave() {
  state.value.logs.unshift({
    id: `${Date.now()}`,
    day: state.value.day,
    type: 'system',
    title: '手动存档',
    text: '当前进度已保存到后端存档。',
    major: false,
  })
  await persistState()
}

function resolveEvent(choiceId) {
  if (!state.value?.pendingEvent) return
  runServerAction(async () => {
    const game = await gameApi.resolveEvent(currentGameId.value, state.value.pendingEvent.id, choiceId)
    commitGame(game)
  }, '正在处理事件并继续游戏...')
}

function changePolicy({ type, value }) {
  runServerAction(async () => commitGame(await gameApi.updatePolicy(currentGameId.value, { type, value })))
}

function build(buildingId) {
  runServerAction(async () => commitGame(await gameApi.build(currentGameId.value, buildingId)))
}

function changeBuildingWorkers({ buildingId, value }) {
  runServerAction(async () => commitGame(await gameApi.updateWorkers(currentGameId.value, { buildingId, value })))
}

function research(techId) {
  runServerAction(async () => commitGame(await gameApi.research(currentGameId.value, techId)))
}

function changeFormationType(formationId) {
  runServerAction(async () => commitGame(await gameApi.updateFormationType(currentGameId.value, formationId)))
}

function changeFormation({ path, value }) {
  runServerAction(async () => commitGame(await gameApi.updateFormation(currentGameId.value, { path, value })))
}

function action(actionId) {
  runServerAction(async () =>
    commitGame(await gameApi.nationalAction(currentGameId.value, { actionId, targetNodeId: selectedTarget.value?.id })),
  )
}

function diplomacy({ targetNationId, actionId }) {
  runServerAction(async () => commitGame(await gameApi.diplomacyAction(currentGameId.value, { targetNationId, actionId })))
}

function attack(mode) {
  if (!selectedTarget.value) return
  runServerAction(async () =>
    commitGame(await gameApi.attack(currentGameId.value, { targetNodeId: selectedTarget.value.id, attackMode: mode })),
  )
}

async function runServerAction(action, message = '正在同步游戏状态...') {
  if (syncing.value) {
    serverError.value = '上一条操作还在结算中，请稍等一下。'
    return
  }
  syncing.value = true
  actionMessage.value = message
  serverError.value = ''
  try {
    await action()
  } catch (error) {
    serverError.value = error.message || '后端请求失败。'
    console.error(error)
  } finally {
    syncing.value = false
    actionMessage.value = ''
  }
}

async function withServerError(action) {
  serverError.value = ''
  try {
    await action()
  } catch (error) {
    serverError.value = error.message || '后端请求失败。'
    console.error(error)
  }
}
</script>

<template>
  <template v-if="!state">
    <p v-if="serverError" class="sync-error start-error">{{ serverError }}</p>
    <StartScreen
      v-model:selected-nation-id="selectedNationId"
      v-model:selected-difficulty-id="selectedDifficultyId"
      :selectable-nations="selectableNations"
      :difficulties="DIFFICULTIES"
      :loaded-save-exists="loadedSaveExists"
      @start="startGame"
      @continue="continueGame"
      @reset-save="resetSave"
    />
  </template>

  <main v-else class="game-shell">
    <p v-if="serverError" class="sync-error">{{ serverError }}</p>

    <GameTopbar
      :state="state"
      :player-nation="playerNation"
      :difficulty="DIFFICULTIES[state.difficultyId]"
      :speed-options="GAME_RULES.speedOptions"
      :syncing="syncing"
      :action-message="actionMessage"
      @set-speed="setSpeed"
      @set-paused="setPaused"
      @next-day="nextDay"
      @manual-save="manualSave"
    />

    <section v-if="state.gameOver" class="game-over" :class="state.gameOver.type">
      <h2>{{ state.gameOver.title }}</h2>
      <p>{{ state.gameOver.text }}</p>
    </section>

    <EventModal v-if="state.pendingEvent" :event="state.pendingEvent" :node="pendingEventNode" @resolve="resolveEvent" />

    <div class="game-layout">
      <GameSidebar v-model:active-page="activePage" :state="state" :player-nation="playerNation" :pages="gamePages" />

      <section class="content-area">
        <ResourceBoard :state="state" :player="player" />

        <BuildPage
          v-if="activePage === 'build'"
          :state="state"
          :player="player"
          @build="build"
          @policy-change="changePolicy"
          @worker-change="changeBuildingWorkers"
        />
        <TechPage v-else-if="activePage === 'tech'" :player="player" @research="research" />
        <ArmyPage
          v-else-if="activePage === 'army'"
          :state="state"
          :player="player"
          :player-nation="playerNation"
          @formation-type-change="changeFormationType"
          @formation-change="changeFormation"
          @action="action"
        />
        <ExternalPage
          v-else-if="activePage === 'external'"
          :state="state"
          :player="player"
          @select-node="selectNode"
          @select-target="selectTarget"
          @attack="attack"
          @diplomacy="diplomacy"
        />
        <EventsPage v-else-if="activePage === 'events'" :state="state" />
      </section>
    </div>
  </main>
</template>
