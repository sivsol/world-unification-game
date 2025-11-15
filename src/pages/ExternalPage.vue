<script setup>
import { computed } from 'vue'
import { DIPLOMACY_ACTIONS, MAP_EDGES, NATIONS } from '../data/gameData'
import {
  formatNumber,
  getAttackLockReason,
  getAttackTargets,
  getComprehensivePower,
  getNationLandUsage,
  getOwnedNodes,
  getRouteChoiceRequirement,
  getSurpriseState,
} from '../utils/gameEngine'

const props = defineProps({
  state: { type: Object, required: true },
  player: { type: Object, required: true },
})

defineEmits(['select-node', 'select-target', 'attack', 'diplomacy'])

const selectedNode = computed(() => props.state.nodes[props.state.selectedNodeId])
const selectedTarget = computed(() => (props.state.selectedTargetId ? props.state.nodes[props.state.selectedTargetId] : null))
const ownedNodes = computed(() => getOwnedNodes(props.state, props.state.playerNationId))
const attackTargets = computed(() => getAttackTargets(props.state, props.state.playerNationId))
const routeRequirement = computed(() => getRouteChoiceRequirement(props.state, props.state.playerNationId))
const allNodes = computed(() => Object.values(props.state.nodes))
const visibleEdges = computed(() =>
  MAP_EDGES.map((edge) => ({
    ...edge,
    aNode: props.state.nodes[edge.a],
    bNode: props.state.nodes[edge.b],
  })).filter((edge) => edge.aNode && edge.bNode),
)
const targetSurprise = computed(() => (selectedTarget.value ? getSurpriseState(props.state, selectedTarget.value.id) : null))
const nationIntelList = computed(() =>
  Object.values(NATIONS)
    .filter((nation) => nation.id !== props.state.playerNationId)
    .map((config) => {
      const nation = props.state.nations[config.id]
      const owned = getOwnedNodes(props.state, config.id)
      const relation = props.player.relations?.[config.id] ?? 0
      const attackableNode = attackTargets.value.find((node) => node.ownerId === config.id)
      const lockReason = attackableNode
        ? ''
        : owned.length
          ? getAttackLockReason(props.state, owned[0].id, props.state.playerNationId)
          : '该势力已经没有领土。'
      return {
        ...config,
        state: nation,
        ownedCount: owned.length,
        power: getComprehensivePower(props.state, config.id),
        relation,
        relationLabel: relationText(relation, config.id),
        land: getNationLandUsage(props.state, config.id),
        attackStatus: lockReason ? '暂不可攻' : '可进攻',
        attackReason: shortenReason(lockReason),
        traitSummary: (config.traits || []).slice(0, 2).join('、'),
        latestIntel: props.state.aiIntel?.[config.id],
        atWar: props.player.atWarWith?.includes(config.id),
        allied: props.player.allies?.includes(config.id),
      }
    }),
)

function ownerColor(node) {
  return NATIONS[node.ownerId]?.color || '#64748b'
}

function relationText(value, nationId) {
  if (nationId === 'M01') return '死敌'
  if (value >= 70) return '亲密'
  if (value >= 35) return '友好'
  if (value > -20) return '中立'
  if (value > -60) return '紧张'
  return '敌对'
}

function routeTag(item) {
  if (!item.state?.alive) return '已灭亡'
  if (item.atWar) return '交战中'
  if (item.allied) return '盟友'
  if (item.id === 'M01') return '魔王城'
  return item.attackStatus
}

function canDiplomacy(nationId) {
  return nationId !== 'M01' && props.state.nations[nationId]?.alive
}

function shortenReason(text) {
  if (!text) return ''
  return text.length > 32 ? `${text.slice(0, 32)}…` : text
}
</script>

<template>
  <section class="page-section">
    <div class="section-heading">
      <div>
        <p class="eyebrow">External</p>
        <h2>对外行动</h2>
      </div>
      <p>地图、目标选择、战争与外交都放在这里，避免和内政建设互相挤在一起。</p>
    </div>

    <div class="page-grid external-page">
      <section class="panel map-panel">
        <div class="panel-title">
          <div>
            <p class="eyebrow">World Map</p>
            <h2>世界地图节点</h2>
          </div>
          <span>{{ ownedNodes.length }} 个节点归属我国</span>
        </div>

        <svg viewBox="0 0 100 100" class="world-map" role="img" aria-label="世界地图节点图">
          <line
            v-for="edge in visibleEdges"
            :key="edge.id"
            :x1="edge.aNode.x"
            :y1="edge.aNode.y"
            :x2="edge.bNode.x"
            :y2="edge.bNode.y"
            class="map-edge"
          />
          <g
            v-for="node in allNodes"
            :key="node.id"
            class="map-node"
            :class="{
              selected: selectedNode?.id === node.id,
              target: selectedTarget?.id === node.id,
              attackable: attackTargets.some((target) => target.id === node.id),
              capital: node.capital,
            }"
            @click="$emit('select-node', node.id)"
          >
            <circle :cx="node.x" :cy="node.y" :r="node.capital ? 2.8 : 2.1" :fill="ownerColor(node)" />
            <text :x="node.x + 2.8" :y="node.y + 1.2">{{ node.capital ? node.name : node.id }}</text>
          </g>
        </svg>
      </section>

      <div class="stacked-panels">
        <section class="panel">
          <div class="panel-title">
            <div>
              <p class="eyebrow">Node</p>
              <h2>节点详情</h2>
            </div>
          </div>

          <template v-if="selectedNode">
            <div class="detail-list">
              <p><span>名称</span><strong>{{ selectedNode.name }}</strong></p>
              <p><span>归属</span><strong>{{ NATIONS[selectedNode.ownerId]?.name }}</strong></p>
              <p><span>定位</span><strong>{{ selectedNode.role }}</strong></p>
              <p><span>地形</span><strong>{{ selectedNode.terrain }}</strong></p>
              <p><span>人口 / 驻军</span><strong>{{ formatNumber(selectedNode.population) }} / {{ formatNumber(selectedNode.garrison) }}</strong></p>
              <p><span>城防 / 警戒</span><strong>{{ selectedNode.defense }} / {{ selectedNode.alert }}</strong></p>
              <p><span>粮食 / 矿物潜力</span><strong>{{ selectedNode.foodPotential }} / {{ selectedNode.orePotential }}</strong></p>
              <p><span>特殊</span><strong>{{ selectedNode.special }}</strong></p>
            </div>
          </template>
        </section>

        <section class="panel">
          <div class="panel-title">
            <div>
              <p class="eyebrow">War</p>
              <h2>可攻击目标</h2>
            </div>
          </div>

          <p class="hint-text" v-if="!state.route">
            战略路线门槛：综合国力 {{ formatNumber(routeRequirement.currentPower) }} /
            {{ formatNumber(routeRequirement.requiredPower) }}。
            <span v-if="routeRequirement.canStart">已可选择讨魔路线或征服路线；第一次进攻会决定路线。</span>
            <span v-else>国力达标后，才可以选择攻打魔王城或攻打其他国家。</span>
          </p>
          <p class="hint-text" v-else-if="state.route === 'demon'">
            当前为讨魔路线：攻打魔王城不需要相邻；魔王城威胁解决前，不能主动进攻其他国家。
          </p>
          <p class="hint-text" v-else>当前为征服路线：所有进攻都需要目标与我国领土相邻。</p>

          <div class="target-list">
            <p v-if="!attackTargets.length" class="empty-text">当前没有可攻击目标。优先发展内政、研究、建设和军队，提升综合国力。</p>
            <button
              v-for="target in attackTargets"
              :key="target.id"
              :class="{ active: selectedTarget?.id === target.id }"
              @click="$emit('select-target', target.id)"
            >
              <strong>{{ target.name }}</strong>
              <span>
                {{ NATIONS[target.ownerId]?.name }} · 城防 {{ target.defense }} · 警戒 {{ target.alert }}
                <template v-if="target.ownerId === 'M01' && state.route !== 'conquest'"> · 讨魔远征</template>
              </span>
            </button>
          </div>

          <div v-if="selectedTarget" class="attack-box">
            <h3>{{ selectedTarget.name }}</h3>
            <p v-if="targetSurprise">
              偷袭判定：<strong>{{ targetSurprise.label }}</strong>
              <span>（综合警戒 {{ targetSurprise.score }}）</span>
            </p>
            <button :disabled="targetSurprise?.mode !== 'surprise'" @click="$emit('attack', 'surprise')">发动偷袭</button>
            <button class="danger" @click="$emit('attack', 'declare')">正面宣战</button>
          </div>
        </section>

        <section class="panel">
          <div class="panel-title">
            <div>
              <p class="eyebrow">Intel</p>
              <h2>国家情报与外交</h2>
            </div>
          </div>
          <div class="nation-intel-list">
            <article v-for="nation in nationIntelList" :key="nation.id" class="nation-intel-card">
              <header>
                <div>
                  <span class="nation-color" :style="{ background: nation.color }"></span>
                  <strong>{{ nation.name }}</strong>
                  <small>{{ nation.race }} · {{ nation.aiPersonality }}</small>
                </div>
                <em>{{ routeTag(nation) }}</em>
              </header>

              <div class="intel-grid">
                <span>国力 <strong>{{ formatNumber(nation.power) }}</strong></span>
                <span>城池 <strong>{{ nation.ownedCount }}</strong></span>
                <span>军队 <strong>{{ formatNumber(nation.state?.army) }}</strong></span>
                <span>粮食 <strong>{{ formatNumber(nation.state?.food) }}</strong></span>
                <span>稳定 <strong>{{ Math.round(nation.state?.stability || 0) }}</strong></span>
                <span>关系 <strong>{{ nation.relationLabel }} {{ Math.round(nation.relation) }}</strong></span>
              </div>

              <p v-if="nation.traitSummary" class="intel-traits">{{ nation.traitSummary }}</p>
              <p v-if="nation.latestIntel" class="intel-event">
                第 {{ nation.latestIntel.day }} 天情报：{{ nation.latestIntel.text }}
              </p>
              <p v-if="nation.attackReason" class="intel-reason">{{ nation.attackReason }}</p>

              <div v-if="canDiplomacy(nation.id)" class="intel-actions">
                <button
                  v-for="item in DIPLOMACY_ACTIONS"
                  :key="item.id"
                  @click="$emit('diplomacy', { targetNationId: nation.id, actionId: item.id })"
                >
                  {{ item.name }}
                </button>
              </div>
              <div v-else class="intel-actions muted">
                <span>{{ nation.id === 'M01' ? '魔王城不可进行普通外交。' : '该势力无法外交。' }}</span>
              </div>
            </article>
          </div>
        </section>
      </div>
    </div>
  </section>
</template>
