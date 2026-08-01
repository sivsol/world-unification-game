<script setup>
defineProps({
  state: { type: Object, required: true },
  playerNation: { type: Object, required: true },
  pages: { type: Array, required: true },
  activePage: { type: String, required: true },
})

defineEmits(['update:activePage'])
</script>

<template>
  <aside class="side-panel">
    <section class="nation-summary">
      <span class="nation-color large" :style="{ background: playerNation.color }"></span>
      <div>
        <h2>{{ playerNation.name }}</h2>
        <p>{{ playerNation.race }} · {{ playerNation.aiPersonality }}</p>
      </div>
    </section>

    <nav class="page-nav" aria-label="游戏页面">
      <button
        v-for="page in pages"
        :key="page.id"
        :class="{ active: activePage === page.id }"
        @click="$emit('update:activePage', page.id)"
      >
        <strong>{{ page.label }}</strong>
        <span>{{ page.hint }}</span>
      </button>
    </nav>

    <section class="side-card">
      <p class="eyebrow">当前路线</p>
      <strong>{{ state.route === 'demon' ? '讨伐魔王城' : state.route === 'conquest' ? '世界征服' : '尚未决定' }}</strong>
      <span>{{ state.paused ? '已暂停' : `运行中 · ${state.speed} 倍速` }}</span>
    </section>
  </aside>
</template>
