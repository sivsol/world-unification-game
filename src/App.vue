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
import {
  advanceOneDay,
  canAttackNode,
  clearSave,
  createNewGame,
  hasSaveGame,
  loadGame,
  performDiplomacyAction,
  performNationalAction,
  resolvePendingEventChoice,
  resolvePlayerAttack,
  saveGame,
  startConstruction,
  startResearch,
  updateBuildingWorkers,
  updateFormation,
  updateFormationType,
  updatePolicy,
} from './utils/gameEngine'

const state = ref(null)
const selectedNationId = ref('N01')
const selectedDifficultyId = ref('standard')
const loadedSaveExists = ref(false)
const activePage = ref('build')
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
    if (state.value) persist()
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
      commit(advanceOneDay(state.value))
    }, (GAME_RULES.secondsPerGameDay * 1000) / state.value.speed)
  },
)

watch(
  () => state.value?.pendingEvent?.id,
  (eventId) => {
    if (eventId && state.value?.pauseOnMajorEvent) state.value.paused = true
  },
)

async function refreshSaveStatus() {
  loadedSaveExists.value = await hasSaveGame()
}

function commit(nextState, shouldSave = true) {
  state.value = nextState
  if (shouldSave) persist()
}

async function persist() {
  if (!state.value) return
  await saveGame(state.value)
  loadedSaveExists.value = true
}

async function startGame() {
  state.value = createNewGame(selectedNationId.value, selectedDifficultyId.value)
  activePage.value = 'build'
  await persist()
}

async function continueGame() {
  const save = await loadGame()
  if (save) {
    state.value = save
    activePage.value = 'build'
  }
}

async function resetSave() {
  await clearSave()
  loadedSaveExists.value = false
}

function setPaused(paused) {
  state.value.paused = paused
  persist()
}

function setSpeed(speed) {
  state.value.speed = speed
  persist()
}

function nextDay(days = 1) {
  let next = state.value
  for (let i = 0; i < days; i += 1) {
    next = advanceOneDay(next)
    if (next.pendingEvent || next.gameOver) break
  }
  commit(next)
}

function selectNode(nodeId) {
  state.value.selectedNodeId = nodeId
  if (state.value.nodes[nodeId]?.ownerId !== state.value.playerNationId && canAttackNode(state.value, nodeId)) {
    state.value.selectedTargetId = nodeId
  }
  persist()
}

function selectTarget(nodeId) {
  state.value.selectedTargetId = nodeId
  state.value.selectedNodeId = nodeId
  persist()
}

async function manualSave() {
  state.value.logs.unshift({
    id: `${Date.now()}`,
    day: state.value.day,
    type: 'system',
    title: '手动存档',
    text: '当前进度已保存到本机浏览器。',
    major: false,
  })
  await persist()
}

function resolveEvent(choiceId) {
  commit(resolvePendingEventChoice(state.value, choiceId))
}

function changePolicy({ type, value }) {
  commit(updatePolicy(state.value, type, value))
}

function build(buildingId) {
  commit(startConstruction(state.value, buildingId))
}

function changeBuildingWorkers({ buildingId, value }) {
  commit(updateBuildingWorkers(state.value, buildingId, value))
}

function research(techId) {
  commit(startResearch(state.value, techId))
}

function changeFormationType(formationId) {
  commit(updateFormationType(state.value, formationId))
}

function changeFormation({ path, value }) {
  commit(updateFormation(state.value, path, value))
}

function action(actionId) {
  commit(performNationalAction(state.value, actionId, selectedTarget.value?.id))
}

function diplomacy({ targetNationId, actionId }) {
  commit(performDiplomacyAction(state.value, targetNationId, actionId))
}

function attack(mode) {
  if (!selectedTarget.value) return
  const next = resolvePlayerAttack(state.value, selectedTarget.value.id, mode)
  if (next.pauseOnMajorEvent) next.paused = true
  commit(next)
}
</script>

<template>
  <StartScreen
    v-if="!state"
    v-model:selected-nation-id="selectedNationId"
    v-model:selected-difficulty-id="selectedDifficultyId"
    :selectable-nations="selectableNations"
    :difficulties="DIFFICULTIES"
    :loaded-save-exists="loadedSaveExists"
    @start="startGame"
    @continue="continueGame"
    @reset-save="resetSave"
  />

  <main v-else class="game-shell">
    <GameTopbar
      :state="state"
      :player-nation="playerNation"
      :difficulty="DIFFICULTIES[state.difficultyId]"
      :speed-options="GAME_RULES.speedOptions"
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
