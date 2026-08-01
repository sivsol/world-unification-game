<script setup>
import { computed } from 'vue'
import { BUILDINGS, TAX_POLICIES } from '../data/gameData'
import {
  formatNumber,
  getBuildingLevelCap,
  getBuildingWorkerCapacity,
  getMissingTechNames,
  getNationLandUsage,
  getPopulationUsage,
  isUnlockedByTech,
} from '../utils/gameEngine'

const props = defineProps({
  state: { type: Object, required: true },
  player: { type: Object, required: true },
})

defineEmits(['build', 'policy-change', 'worker-change'])

const landUsage = computed(() => getNationLandUsage(props.state, props.state.playerNationId))
const populationUsage = computed(() => getPopulationUsage(props.state, props.state.playerNationId))
const allBuildings = computed(() =>
  Object.values(BUILDINGS).filter((building) => (props.player.buildings[building.id] || 0) < building.maxLevel),
)
const builtBuildings = computed(() => Object.values(BUILDINGS).filter((building) => (props.player.buildings[building.id] || 0) > 0))
const queuedCount = (buildingId) =>
  (props.player.constructionQueue || []).filter((item) => item.buildingId === buildingId).length
const effectiveLevel = (buildingId) => (props.player.buildings[buildingId] || 0) + queuedCount(buildingId)
const availableBuildings = computed(() =>
  allBuildings.value.filter(
    (building) => isUnlockedByTech(props.player, building) && effectiveLevel(building.id) < buildingLevelCap(building),
  ),
)
const cappedBuildings = computed(() =>
  allBuildings.value.filter((building) => {
    return isUnlockedByTech(props.player, building) && effectiveLevel(building.id) >= buildingLevelCap(building) && (props.player.buildings[building.id] || 0) < building.maxLevel
  }),
)
const lockedBuildings = computed(() => allBuildings.value.filter((building) => !isUnlockedByTech(props.player, building)))

function requirementLabel(item) {
  const names = getMissingTechNames(props.player, item)
  return names.length ? `需要科技：${names.join('、')}` : '已解锁'
}

function workerCapacity(buildingId) {
  return getBuildingWorkerCapacity(props.player, buildingId)
}

function buildingLevelCap(building) {
  return getBuildingLevelCap(props.player, building)
}

function workerCount(buildingId) {
  return Math.round(Number(props.player.buildingWorkers?.[buildingId] || 0))
}

function buildingProductionText(building) {
  const level = Number(props.player.buildings[building.id] || 0)
  const capacity = workerCapacity(building.id)
  const factor = capacity > 0 ? Math.min(1.25, workerCount(building.id) / capacity) : 0
  const production = Object.entries(building.production || {}).map(([resource, amount]) => `${resourceName(resource)} ${signed(amount * level * factor)}/天`)
  const modifiers = Object.entries(building.modifiers || {}).map(([key, value]) => `${modifierName(key)} ${signed(value * level)}`)
  return [...production, ...modifiers].join('，') || '该建筑主要提供被动效果。'
}

function resourceName(key) {
  return {
    food: '粮食',
    wood: '木材',
    stone: '石料',
    ore: '矿物',
    gold: '金币',
    knowledge: '知识',
    weapons: '武器',
    armor: '护甲',
  }[key] || key
}

function modifierName(key) {
  return {
    populationCapacity: '人口承载',
    happiness: '幸福',
    diplomacy: '外交',
    recruit: '征兵效率',
    morale: '士气',
    defense: '城防',
    alert: '警戒',
    fatigueRecovery: '疲劳恢复',
  }[key] || key
}

function signed(value) {
  const rounded = Math.round(Number(value || 0))
  return `${rounded >= 0 ? '+' : ''}${formatNumber(rounded)}`
}
</script>

<template>
  <section class="page-section">
    <div class="section-heading">
      <div>
        <p class="eyebrow">Build</p>
        <h2>城市建设</h2>
      </div>
      <p>税率、建筑升级、建筑工人分配都在这里处理。工人越接近建筑容量，产出越高。</p>
    </div>

    <div class="page-grid build-page">
      <article class="panel build-selector">
        <div class="panel-title">
          <div>
            <p class="eyebrow">Population</p>
            <h2>人口与税率</h2>
          </div>
          <span>空闲 {{ formatNumber(populationUsage.idle) }}</span>
        </div>

        <div class="form-grid">
          <label>
            税率
            <select :value="player.taxPolicy" @change="$emit('policy-change', { type: 'taxPolicy', value: $event.target.value })">
              <option v-for="policy in TAX_POLICIES" :key="policy.id" :value="policy.id">{{ policy.name }}</option>
            </select>
          </label>
          <div class="population-box">
            <span>总人口 {{ formatNumber(populationUsage.total) }}</span>
            <span>军队 {{ formatNumber(populationUsage.army) }}</span>
            <span>建筑工人 {{ formatNumber(populationUsage.buildingWorkers) }}</span>
            <span :class="{ warning: populationUsage.overAssigned > 0 }">繁忙 {{ formatNumber(populationUsage.busy) }}</span>
          </div>
        </div>

        <div class="worker-list">
          <h3>建筑人员分配</h3>
          <p v-if="!builtBuildings.length" class="empty-text">还没有已完工建筑。建成农田、伐木场等建筑后，就能在这里分配人员。</p>
          <article v-for="building in builtBuildings" :key="building.id" class="worker-row">
            <div>
              <strong>{{ building.name }} Lv.{{ player.buildings[building.id] }}</strong>
              <small>{{ buildingProductionText(building) }}</small>
            </div>
            <label>
              人员
              <input
                type="number"
                min="0"
                step="100"
                :max="workerCapacity(building.id)"
                :value="workerCount(building.id)"
                @input="$emit('worker-change', { buildingId: building.id, value: $event.target.value })"
              />
              <span>/ {{ formatNumber(workerCapacity(building.id)) }}</span>
            </label>
          </article>
        </div>
      </article>

      <article class="panel">
        <div class="panel-title">
          <div>
            <p class="eyebrow">Available</p>
            <h2>可升级建设</h2>
          </div>
          <span>土地 {{ landUsage.usedLand }} / {{ landUsage.totalLand }}（潜力 {{ landUsage.potentialLand }}）</span>
        </div>
        <div class="build-list rich">
          <button v-for="building in availableBuildings" :key="building.id" @click="$emit('build', building.id)">
            <strong>{{ building.name }} Lv.{{ effectiveLevel(building.id) }} / {{ buildingLevelCap(building) }}<span v-if="queuedCount(building.id)">（在建 {{ queuedCount(building.id) }}）</span></strong>
            <span>{{ building.category }} · {{ building.days }} 天 · 占地 {{ building.land }}</span>
            <small>{{ building.effectText }}</small>
          </button>
        </div>

        <div v-if="cappedBuildings.length" class="locked-list">
          <h3>发展上限不足</h3>
          <article v-for="building in cappedBuildings" :key="building.id">
            <strong>{{ building.name }}</strong>
            <span>当前上限 Lv.{{ buildingLevelCap(building) }} / 最终上限 Lv.{{ building.maxLevel }}，需要继续研究内政开发。</span>
          </article>
        </div>

        <div class="queue-list" v-if="player.constructionQueue.length">
          <h3>建造队列</h3>
          <p v-for="item in player.constructionQueue" :key="item.id">
            <strong>{{ BUILDINGS[item.buildingId].name }}</strong>
            <span>剩余 {{ item.remainingDays }} / {{ item.totalDays }} 天</span>
          </p>
        </div>

        <div v-if="lockedBuildings.length" class="locked-list">
          <h3>待解锁建设</h3>
          <article v-for="building in lockedBuildings" :key="building.id">
            <strong>{{ building.name }}</strong>
            <span>{{ building.category }} · {{ requirementLabel(building) }}</span>
          </article>
        </div>
      </article>
    </div>
  </section>
</template>
