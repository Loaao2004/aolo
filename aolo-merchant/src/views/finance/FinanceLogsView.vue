<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import MIcon from '@/components/MIcon.vue'
import {
  WALLET_LOG_TYPES,
  WALLET_LOG_TYPE_LABEL,
  WALLET_LOG_TYPE_TONE,
  listWalletLogs,
  type WalletLog,
} from '@/api/finance'
import { formatDateTime } from '@/utils/format'

const router = useRouter()
const list = ref<WalletLog[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const activeType = ref('')
const loading = ref(false)

const TABS = [{ value: '', label: '全部类型' }, ...WALLET_LOG_TYPES]

async function load() {
  loading.value = true
  try {
    const res = await listWalletLogs({ type: activeType.value || undefined, pageNum: page.value, pageSize })
    list.value = res.list || []
    total.value = res.total || 0
  } catch { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

function pick(v: string) {
  if (activeType.value === v) return
  activeType.value = v
  page.value = 1
  load()
}

function go(p: number) {
  if (p < 1 || p > Math.ceil(total.value / pageSize) || p === page.value) return
  page.value = p
  load()
}

function money(v?: number | null) {
  return `¥${Number(v ?? 0).toFixed(2)}`
}

onMounted(load)
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">资金流水</h1>
      <p class="page-desc">账户余额的每一笔变动：结算入账、提现申请、提现打款与退款调整。</p>
    </div>
    <div class="page-head-actions">
      <button class="btn btn-outline btn-sm" type="button" @click="router.push('/finance/settlements')">
        <MIcon name="bag" />查看结算单
      </button>
      <button class="btn btn-outline btn-sm" type="button" @click="router.push('/finance')">
        <MIcon name="wallet" />返回资金总览
      </button>
    </div>
  </div>

  <section class="card">
    <div class="card-head logs-head">
      <div class="card-title">余额变动记录<span>共 {{ total }} 笔 · 按发生时间倒序</span></div>
      <div class="tabs log-tabs" role="tablist" aria-label="流水类型">
        <button
          v-for="t in TABS"
          :key="t.value"
          class="tab"
          :class="{ 'is-active': activeType === t.value }"
          type="button"
          role="tab"
          :aria-selected="activeType === t.value"
          @click="pick(t.value)"
        >{{ t.label }}</button>
      </div>
    </div>

    <div v-if="list.length" class="table-wrap">
      <table class="data" aria-label="资金流水列表">
        <thead>
          <tr>
            <th>发生时间</th>
            <th>类型</th>
            <th class="num">变更金额</th>
            <th class="num">变动后余额</th>
            <th>关联单号</th>
            <th class="col-hide-sm">备注</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="l in list" :key="l.id">
            <td class="time-cell">{{ formatDateTime(l.createTime) }}</td>
            <td><span class="pill" :class="WALLET_LOG_TYPE_TONE[l.type] || 'gray'">{{ WALLET_LOG_TYPE_LABEL[l.type] || l.type }}</span></td>
            <td class="num amount" :class="l.amount >= 0 ? 'pos' : 'neg'">
              {{ l.amount >= 0 ? '+' : '−' }}¥{{ Math.abs(Number(l.amount)).toFixed(2) }}
            </td>
            <td class="num">{{ money(l.balanceAfter) }}</td>
            <td class="mono">{{ l.refNo || '—' }}</td>
            <td class="col-hide-sm remark">{{ l.remark || '—' }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-else-if="!loading" class="empty">
      <MIcon name="trending-up" />
      <b>暂无资金流水</b>
      <p>结算单打款、提现申请与退款调整都会记录在这里。</p>
    </div>
    <div v-else class="empty"><p>正在加载流水…</p></div>

    <div class="card-foot">
      <span class="pager-total">共 {{ total }} 笔 · 每页 {{ pageSize }} 笔</span>
      <div class="pager">
        <button class="page-btn" type="button" :disabled="page <= 1" aria-label="上一页" @click="go(page - 1)">‹</button>
        <button class="page-btn is-active" type="button" aria-current="page">{{ page }}</button>
        <span class="muted">/ {{ Math.max(1, Math.ceil(total / pageSize)) }}</span>
        <button class="page-btn" type="button" :disabled="page >= Math.ceil(total / pageSize)" aria-label="下一页" @click="go(page + 1)">›</button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.logs-head { align-items: flex-start; gap: 12px; flex-wrap: wrap; }
.log-tabs { flex-wrap: wrap; }
.log-tabs .tab { padding: 6px 10px; font-size: 12px; }
.pos { color: var(--success); }
.neg { color: var(--ink-soft); }
.remark { max-width: 260px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--sub); }
.card-foot { display: flex; align-items: center; gap: 10px; }
.card-foot .pager { margin-left: auto; }
.muted { color: var(--muted); font-size: 12px; }
@media (max-width: 680px) {
  .logs-head { flex-direction: column; align-items: stretch; }
  .log-tabs { overflow-x: auto; flex-wrap: nowrap; }
  .log-tabs .tab { flex: none; }
  .card-foot { flex-wrap: wrap; }
  .card-foot .pager { margin-left: 0; }
}
</style>
