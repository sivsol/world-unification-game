<script setup>
import { computed } from 'vue'
import {
  calculateDailyResourceRates,
  formatNumber,
  getComprehensivePower,
  getNationLandUsage,
  getOwnedNodes,
  getPopulationUsage,
} from '../utils/gameEngine'

const props = defineProps({
  state: { type: Object, required: true },
  player: { type: Object, required: true },
})

const ownedNodes = computed(() => getOwnedNodes(props.state, props.state.playerNationId))
const landUsage = computed(() => getNationLandUsage(props.state, props.state.playerNationId))
const populationUsage = computed(() => getPopulationUsage(props.state, props.state.playerNationId))
const rates = computed(() => calculateDailyResourceRates(props.state, props.state.playerNationId))
const totalPlayerPower = computed(() => getComprehensivePower(props.state, props.state.playerNationId))

const resourceCards = computed(() => [
  { label: '综合国力', value: formatNumber(totalPlayerPower.value), tone: 'gold' },
  {
    label: '人口',
    value: formatNumber(populationUsage.value.total),
    detail: `繁忙 ${formatNumber(populationUsage.value.busy)} / 空闲 ${formatNumber(populationUsage.value.idle)}`,
    tone: populationUsage.value.overAssigned > 0 ? 'danger' : 'normal',
  },
  { label: '军队', value: formatNumber(props.player.army), rate: rates.value.army },
  { label: '粮食', value: formatNumber(props.player.food), rate: rates.value.food },
  { label: '金币', value: formatNumber(props.player.gold), rate: rates.value.gold },
  { label: '稳定 / 幸福', value: `${Math.round(props.player.stability)} / ${Math.round(props.player.happiness)}` },
  { label: '战争疲劳', value: Math.round(props.player.warFatigue), tone: props.player.warFatigue > 45 ? 'danger' : 'normal' },
])

const secondaryResources = computed(() => [
  ['木材', props.player.wood, rates.value.wood],
  ['石料', props.player.stone, rates.value.stone],
  ['矿物', props.player.ore, rates.value.ore],
  ['知识', props.player.knowledge, rates.value.knowledge],
  ['信仰', props.player.faith, rates.value.faith],
  ['武器', props.player.weapons, rates.value.weapons],
  ['护甲', props.player.armor, rates.value.armor],
  ['土地', `${landUsage.value.usedLand} / ${landUsage.value.totalLand}（潜力 ${landUsage.value.potentialLand}）`, null],
  ...(props.player.blessingDays > 0 ? [['赐福剩余', `${props.player.blessingDays} 天`, null]] : []),
])

function rateText(value) {
  if (value == null) return ''
  const rounded = Math.round(Number(value || 0))
  if (rounded === 0) return '±0/天'
  return `${rounded > 0 ? '+' : ''}${formatNumber(rounded)}/天`
}
</script>

<template>
  <section class="resource-board">
    <div class="panel-title">
      <div>
        <p class="eyebrow">Resource</p>
        <h2>本国资源总览</h2>
      </div>
      <span>{{ ownedNodes.length }} 个城池节点归属我国</span>
    </div>

    <div class="resource-main">
      <article v-for="card in resourceCards" :key="card.label" class="resource-card" :class="card.tone">
        <span>{{ card.label }}</span>
        <strong>{{ card.value }}</strong>
        <small v-if="card.detail">{{ card.detail }}</small>
        <em v-if="card.rate != null" :class="{ positive: card.rate > 0, negative: card.rate < 0 }">{{ rateText(card.rate) }}</em>
      </article>
    </div>
    <div class="resource-minor">
      <span v-for="[label, value, rate] in secondaryResources" :key="label">
        {{ label }} {{ typeof value === 'number' ? formatNumber(value) : value }}
        <em v-if="rate != null" :class="{ positive: rate > 0, negative: rate < 0 }">{{ rateText(rate) }}</em>
      </span>
    </div>
  </section>
</template>
