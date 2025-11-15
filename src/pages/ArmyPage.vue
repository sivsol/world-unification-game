<script setup>
import { computed } from 'vue'
import { EQUIPMENT, FORMATIONS, NATIONAL_ACTIONS, UNITS } from '../data/gameData'
import { getMissingTechNames, isUnlockedByTech } from '../utils/gameEngine'

const props = defineProps({
  state: { type: Object, required: true },
  playerNation: { type: Object, required: true },
  player: { type: Object, required: true },
})

defineEmits(['formation-type-change', 'formation-change', 'action'])

const playerUnits = computed(() =>
  props.playerNation.unitPool.map((id) => UNITS[id]).filter((unit) => unit && isUnlockedByTech(props.player, unit)),
)
const lockedUnits = computed(() =>
  props.playerNation.unitPool.map((id) => UNITS[id]).filter((unit) => unit && !isUnlockedByTech(props.player, unit)),
)
const equipmentOptions = computed(() => Object.values(EQUIPMENT).filter((equipment) => isUnlockedByTech(props.player, equipment)))
const lockedEquipment = computed(() => Object.values(EQUIPMENT).filter((equipment) => !isUnlockedByTech(props.player, equipment)))
const formationOptions = computed(() => Object.values(FORMATIONS).filter((formation) => isUnlockedByTech(props.player, formation)))
const lockedFormations = computed(() => Object.values(FORMATIONS).filter((formation) => !isUnlockedByTech(props.player, formation)))
const nationalActions = computed(() =>
  Object.values(NATIONAL_ACTIONS).map((item) => ({
    ...item,
    locked: !isUnlockedByTech(props.player, item),
    unavailableForNation: item.nationOnly && item.nationOnly !== props.state.playerNationId,
  })),
)
const lockedNationalActions = computed(() => nationalActions.value.filter((item) => item.locked || item.unavailableForNation))
const availableNationalActions = computed(() => nationalActions.value.filter((item) => !item.locked && !item.unavailableForNation))

function lineLabel(line) {
  return { front: '前排', middle: '中军', back: '后排' }[line] || line
}

function requirementLabel(item) {
  const names = getMissingTechNames(props.player, item)
  return names.length ? `需要科技：${names.join('、')}` : '已解锁'
}
</script>

<template>
  <section class="page-section">
    <div class="section-heading">
      <div>
        <p class="eyebrow">Army</p>
        <h2>军队建设</h2>
      </div>
      <p>在这里调整三线兵种、人数与装备，也可以执行征兵和训练类国家行动。</p>
    </div>

    <div class="page-grid army-page">
      <article class="panel wide">
        <div class="panel-title">
          <div>
            <p class="eyebrow">Formation</p>
            <h2>三线战斗编成</h2>
          </div>
          <label>
            阵型
            <select :value="state.formation.formationId" @change="$emit('formation-type-change', $event.target.value)">
              <option v-for="formation in formationOptions" :key="formation.id" :value="formation.id">{{ formation.name }}</option>
            </select>
          </label>
        </div>

        <div v-if="lockedFormations.length" class="unlock-hint">
          <strong>未解锁阵型：</strong>
          <span v-for="formation in lockedFormations" :key="formation.id">{{ formation.name }}（{{ requirementLabel(formation) }}）</span>
        </div>

        <div class="formation-grid">
          <div v-for="line in ['front', 'middle', 'back']" :key="line" class="formation-line">
            <h3>{{ lineLabel(line) }}</h3>
            <label>
              兵种
              <select :value="state.formation[line].unitId" @change="$emit('formation-change', { path: `${line}.unitId`, value: $event.target.value })">
                <option v-for="unit in playerUnits" :key="unit.id" :value="unit.id">{{ unit.name }}</option>
              </select>
            </label>
            <label>
              人数
              <input
                type="number"
                min="0"
                step="50"
                :value="state.formation[line].soldiers"
                @input="$emit('formation-change', { path: `${line}.soldiers`, value: $event.target.value })"
              />
            </label>
            <label>
              武器
              <select :value="state.formation[line].weapon" @change="$emit('formation-change', { path: `${line}.weapon`, value: $event.target.value })">
                <option v-for="equipment in equipmentOptions" :key="equipment.id" :value="equipment.id">{{ equipment.name }}</option>
              </select>
            </label>
            <label>
              护甲
              <select :value="state.formation[line].armor" @change="$emit('formation-change', { path: `${line}.armor`, value: $event.target.value })">
                <option v-for="equipment in equipmentOptions" :key="equipment.id" :value="equipment.id">{{ equipment.name }}</option>
              </select>
            </label>
          </div>
        </div>

        <div v-if="lockedUnits.length || lockedEquipment.length" class="locked-list horizontal">
          <article v-for="unit in lockedUnits" :key="unit.id">
            <strong>{{ unit.name }}</strong>
            <span>{{ unit.type }} · {{ requirementLabel(unit) }}</span>
          </article>
          <article v-for="equipment in lockedEquipment" :key="equipment.id">
            <strong>{{ equipment.name }}</strong>
            <span>装备 · {{ requirementLabel(equipment) }}</span>
          </article>
        </div>
      </article>

      <article class="panel">
        <div class="panel-title">
          <div>
            <p class="eyebrow">Action</p>
            <h2>军政行动</h2>
          </div>
        </div>
        <div class="action-list">
          <button v-for="item in availableNationalActions" :key="item.id" @click="$emit('action', item.id)">
            <strong>{{ item.name }}</strong>
            <span v-if="player.actionCooldowns[item.id]">冷却 {{ player.actionCooldowns[item.id] }} 天</span>
            <small>{{ item.description }}</small>
          </button>
        </div>
        <div v-if="lockedNationalActions.length" class="locked-list">
          <h3>待解锁行动</h3>
          <article v-for="item in lockedNationalActions" :key="item.id">
            <strong>{{ item.name }}</strong>
            <span>{{ item.unavailableForNation ? '该国家不可用' : requirementLabel(item) }}</span>
          </article>
        </div>
      </article>
    </div>
  </section>
</template>
