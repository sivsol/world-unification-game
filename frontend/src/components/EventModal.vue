<script setup>
defineProps({
  event: { type: Object, required: true },
  node: { type: Object, default: null },
})

defineEmits(['resolve'])
</script>

<template>
  <section class="event-backdrop">
    <article class="event-modal" :class="{ major: event.major }">
      <div class="event-header">
        <div>
          <p class="eyebrow">{{ event.type }} · 第 {{ event.day }} 天</p>
          <h2>{{ event.title }}</h2>
        </div>
        <span v-if="node">{{ node.name }}</span>
      </div>
      <p class="event-description">{{ event.description }}</p>
      <div class="event-options">
        <button v-for="option in event.options" :key="option.id" @click="$emit('resolve', option.id)">
          <strong>{{ option.label }}</strong>
          <span>{{ option.description }}</span>
        </button>
      </div>
    </article>
  </section>
</template>
