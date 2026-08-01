<script setup>
defineProps({
  state: { type: Object, required: true },
})
</script>

<template>
  <section class="page-section">
    <div class="section-heading">
      <div>
        <p class="eyebrow">Events</p>
        <h2>事件记录</h2>
      </div>
      <p>这里集中显示事件、战报和系统反馈，方便回看刚才发生了什么。</p>
    </div>

    <div class="page-grid two">
      <article class="panel log-panel">
        <div class="panel-title">
          <div>
            <p class="eyebrow">Log</p>
            <h2>消息记录</h2>
          </div>
        </div>

        <article v-for="log in state.logs" :key="log.id" class="log-entry" :class="{ major: log.major }">
          <div>
            <span>第 {{ log.day }} 天 · {{ log.type }}</span>
            <strong>{{ log.title }}</strong>
          </div>
          <p>{{ log.text }}</p>
        </article>
      </article>

      <article class="panel log-panel">
        <div class="panel-title">
          <div>
            <p class="eyebrow">History</p>
            <h2>已处理事件</h2>
          </div>
        </div>
        <article v-for="event in state.eventHistory" :key="`${event.id}-${event.resolvedDay}`" class="log-entry major">
          <div>
            <span>第 {{ event.day }} 天触发 · 第 {{ event.resolvedDay }} 天处理</span>
            <strong>{{ event.title }}</strong>
          </div>
          <p v-if="event.description" class="event-detail-text">{{ event.description }}</p>
          <p v-if="event.text && event.text !== event.resultText" class="event-public-text">公开情报：{{ event.text }}</p>
          <p>{{ event.resultText }}</p>
        </article>
        <p v-if="!state.eventHistory.length" class="empty-text">还没有处理过随机事件。</p>
      </article>
    </div>
  </section>
</template>
