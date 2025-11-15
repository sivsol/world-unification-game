<script setup>
import { computed } from 'vue'
import { TECHNOLOGIES } from '../data/gameData'

const props = defineProps({
  player: { type: Object, required: true },
})

defineEmits(['research'])

const currentResearch = computed(() => (props.player.currentResearch ? TECHNOLOGIES[props.player.currentResearch.techId] : null))
const availableTechs = computed(() =>
  Object.values(TECHNOLOGIES).filter((tech) => {
    if (props.player.technologies.includes(tech.id)) return false
    return (tech.requires || []).every((id) => props.player.technologies.includes(id))
  }),
)
const completedTechs = computed(() => props.player.technologies.map((id) => TECHNOLOGIES[id]).filter(Boolean))

function modifierText(tech) {
  const labels = {
    landAccess: '可开发土地',
    landEfficiency: '土地效率',
    buildingLevelCap: '建筑上限',
    food: '粮食产出',
    gold: '金币收入',
    knowledge: '知识产出',
    stability: '稳定',
    morale: '士气',
    support: '支援',
    recruit: '征兵',
    equipment: '装备',
    defense: '城防',
    alert: '警戒',
    intelligence: '情报',
    fatigueRecovery: '疲劳恢复',
  }
  return Object.entries(tech.modifiers || {})
    .map(([key, value]) => {
      if (key === 'buildingLevelCap') return `${labels[key]} +${value}`
      if (key === 'landAccess' || key === 'landEfficiency') return `${labels[key]} +${Math.round(value * 100)}%`
      return `${labels[key] || key} +${Math.round(value * 100)}%`
    })
    .join('、')
}
</script>

<template>
  <section class="page-section">
    <div class="section-heading">
      <div>
        <p class="eyebrow">Research</p>
        <h2>研究与发展</h2>
      </div>
      <p>研究一次只能进行一项。研究不只解锁科技，也会决定可开发土地、建筑等级上限和国家发展天花板。</p>
    </div>

    <div class="page-grid two">
      <article class="panel">
        <div class="panel-title">
          <div>
            <p class="eyebrow">Research</p>
            <h2>可研究项目</h2>
          </div>
          <span>已完成 {{ completedTechs.length }}</span>
        </div>
        <div v-if="currentResearch" class="research-card">
          <strong>正在研究：{{ currentResearch.name }}</strong>
          <span>剩余 {{ player.currentResearch.remainingDays }} / {{ player.currentResearch.totalDays }} 天</span>
        </div>
        <div class="build-list rich">
          <button v-for="tech in availableTechs" :key="tech.id" :disabled="Boolean(player.currentResearch)" @click="$emit('research', tech.id)">
            <strong>{{ tech.name }}</strong>
            <span>{{ tech.category }} · {{ tech.days }} 天 · 阶级 {{ tech.tier }}</span>
            <small>{{ tech.unlockText }}</small>
            <small v-if="modifierText(tech)">效果：{{ modifierText(tech) }}</small>
          </button>
        </div>
      </article>

      <article class="panel">
        <div class="panel-title">
          <div>
            <p class="eyebrow">Completed</p>
            <h2>已完成研究</h2>
          </div>
        </div>
        <div v-if="completedTechs.length" class="tag-list">
          <span v-for="tech in completedTechs" :key="tech.id">{{ tech.name }}</span>
        </div>
        <p v-else class="empty-text">还没有完成研究。建议先根据缺口选择土地测绘、农业组织或基础内政。</p>
      </article>
    </div>
  </section>
</template>
