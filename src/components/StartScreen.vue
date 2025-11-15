<script setup>
defineProps({
  selectableNations: { type: Array, required: true },
  difficulties: { type: Object, required: true },
  selectedNationId: { type: String, required: true },
  selectedDifficultyId: { type: String, required: true },
  loadedSaveExists: { type: Boolean, required: true },
})

defineEmits(['update:selectedNationId', 'update:selectedDifficultyId', 'start', 'continue', 'reset-save'])
</script>

<template>
  <main class="start-screen">
    <section class="start-card">
      <p class="eyebrow">那就战！</p>
      <h1>世界统一模拟器 · 第一版骨架</h1>
      <p class="intro">
        选择一个国家开始发展。当前版本已经接入国家、地图节点、建设、科技、战斗、外交、事件和存档规则，可以先跑完整流程，再继续精修数值与演出。
      </p>

      <div class="nation-grid">
        <button
          v-for="nation in selectableNations"
          :key="nation.id"
          class="nation-card"
          :class="{ active: selectedNationId === nation.id }"
          @click="$emit('update:selectedNationId', nation.id)"
        >
          <span class="nation-color" :style="{ background: nation.color }"></span>
          <strong>{{ nation.name }}</strong>
          <small>{{ nation.race }} · {{ nation.aiPersonality }}</small>
          <span>{{ nation.traits.join(' / ') }}</span>
        </button>
      </div>

      <div class="start-options">
        <label>
          难度
          <select :value="selectedDifficultyId" @change="$emit('update:selectedDifficultyId', $event.target.value)">
            <option v-for="difficulty in difficulties" :key="difficulty.id" :value="difficulty.id">
              {{ difficulty.name }}
            </option>
          </select>
        </label>
        <button class="primary" @click="$emit('start')">开始新游戏</button>
        <button v-if="loadedSaveExists" @click="$emit('continue')">继续存档</button>
        <button v-if="loadedSaveExists" class="ghost" @click="$emit('reset-save')">清除存档</button>
      </div>
    </section>
  </main>
</template>
