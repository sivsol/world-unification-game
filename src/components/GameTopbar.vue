<script setup>
defineProps({
  state: { type: Object, required: true },
  playerNation: { type: Object, required: true },
  difficulty: { type: Object, required: true },
  speedOptions: { type: Array, required: true },
  syncing: { type: Boolean, default: false },
  actionMessage: { type: String, default: '' },
})

defineEmits(['set-speed', 'set-paused', 'next-day', 'manual-save'])
</script>

<template>
  <header class="topbar">
    <div>
      <p class="eyebrow">第 {{ state.day }} 天 · {{ difficulty.name }}</p>
      <h1>{{ playerNation.name }}的统一之路</h1>
    </div>
    <div class="day-counter" aria-label="当前游戏天数">
      <span>当前游戏天数</span>
      <strong>第 {{ state.day }} 天</strong>
    </div>
    <div class="top-actions">
      <button
        v-for="speed in speedOptions"
        :key="speed"
        :class="{ active: state.speed === speed }"
        :disabled="syncing"
        @click="$emit('set-speed', speed)"
      >
        {{ speed }}x
      </button>
      <button :disabled="syncing" @click="$emit('set-paused', !state.paused)">{{ state.paused ? '继续' : '暂停' }}</button>
      <button :disabled="syncing || Boolean(state.pendingEvent) || Boolean(state.gameOver)" @click="$emit('next-day', 1)">
        {{ syncing ? '结算中...' : '推进一天' }}
      </button>
      <button :disabled="syncing || Boolean(state.pendingEvent) || Boolean(state.gameOver)" @click="$emit('next-day', 7)">
        {{ syncing ? '结算中...' : '推进七天' }}
      </button>
      <button :disabled="syncing" @click="$emit('manual-save')">手动存档</button>
      <small v-if="syncing || state.pendingEvent" class="top-action-hint">
        {{ syncing ? actionMessage || '正在结算...' : '请先处理当前事件' }}
      </small>
    </div>
  </header>
</template>
