<script setup>
defineProps({
  state: { type: Object, required: true },
  playerNation: { type: Object, required: true },
  difficulty: { type: Object, required: true },
  speedOptions: { type: Array, required: true },
})

defineEmits(['set-speed', 'set-paused', 'next-day', 'manual-save'])
</script>

<template>
  <header class="topbar">
    <div>
      <p class="eyebrow">第 {{ state.day }} 天 · {{ difficulty.name }}</p>
      <h1>{{ playerNation.name }}的统一之路</h1>
    </div>
    <div class="top-actions">
      <button
        v-for="speed in speedOptions"
        :key="speed"
        :class="{ active: state.speed === speed }"
        @click="$emit('set-speed', speed)"
      >
        {{ speed }}x
      </button>
      <button @click="$emit('set-paused', !state.paused)">{{ state.paused ? '继续' : '暂停' }}</button>
      <button @click="$emit('next-day', 1)">推进一天</button>
      <button @click="$emit('next-day', 7)">推进七天</button>
      <button @click="$emit('manual-save')">手动存档</button>
    </div>
  </header>
</template>
