<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import MIcon from '@/components/MIcon.vue'
import WithdrawDialog from '@/components/WithdrawDialog.vue'
import { useAuthStore } from '@/stores/auth'
import {
  FINANCE_WITHDRAW_PERMISSION,
  WITHDRAWAL_STATUS_LABEL,
  WITHDRAWAL_STATUS_TONE,
  getFinanceOverview,
  getWithdrawalDetail,
  listWithdrawals,
  type Withdrawal,
} from '@/api/finance'
import { formatDateTime, formatMoney } from '@/utils/format'

const auth = useAuthStore()
const canWithdraw = computed(() => auth.has(FINANCE_WITHDRAW_PERMISSION))

const list = ref<Withdrawal[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const activeStatus = ref('')
const loading = ref(false)
const available = ref(0)
const applyOpen = ref(false)
const preset = ref<'all' | ''>('')

const TABS = [{ value: '', label: '全部申请' }, ...Object.entries(WITHDRAWAL_STATUS_LABEL).map(([value, label]) => ({ value, label }))]
const pages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<Withdrawal | null>(null)

async function load() {
  loading.value = true
  try {
    const res = await listWithdrawals({ status: activeStatus.value || undefined, pageNum: page.value, pageSize })
    list.value = res.list || []
    total.value = res.total || 0
  } catch { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

async function loadAvailable() {
  try {
    const ov = await getFinanceOverview()
    available.value = Number(ov?.availableAmount ?? 0)
  } catch { /* 拦截器已提示 */ }
}

function pickStatus(v: string) {
  if (activeStatus.value === v) return
  activeStatus.value = v
  page.value = 1
  load()
}

function go(p: number) {
  if (p < 1 || p > pages.value || p === page.value) return
  page.value = p
  load()
}

function openApply(p: 'all' | '') {
  if (!canWithdraw.value) {
    ElMessage.warning('仅商家管理员可申请提现')
    return
  }
  if (available.value < 1) {
    ElMessage.warning('可提现金额不足 ¥1.00，暂不可提现')
    return
  }
  preset.value = p
  applyOpen.value = true
}

async function onSubmitted() {
  activeStatus.value = ''
  page.value = 1
  await Promise.all([load(), loadAvailable()])
}

async function openDetail(row: Withdrawal) {
  detailOpen.value = true
  detailLoading.value = true
  detail.value = null
  try {
    const res = await getWithdrawalDetail(row.id)
    detail.value = res && typeof res === 'object' && 'id' in res ? res : row
  } catch { /* 拦截器已提示 */ } finally {
    detailLoading.value = false
  }
}

function maskAccount(no?: string | null) {
  if (!no) return '—'
  const s = String(no)
  return s.length <= 4 ? s : `**** ${s.slice(-4)}`
}

function money(v?: number | null) {
  return formatMoney(Number(v ?? 0))
}

onMounted(() => { load(); loadAvailable() })
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">提现管理</h1>
      <p class="page-desc">把已结算入账的佣金余额提现到银行卡。申请提交后由平台审核并打款，进度可在本页与通知中查看。</p>
    </div>
    <div class="page-head-actions">
      <span class="avail-chip">可提现 <b class="num">{{ money(available) }}</b></span>
      <button
        class="btn btn-primary btn-sm"
        :class="{ 'is-disabled': !canWithdraw }"
        type="button"
        :aria-disabled="!canWithdraw"
        :data-tip="canWithdraw ? '' : '仅商家管理员可申请提现'"
        @click="openApply('')"
      >
        <MIcon name="wallet" />申请提现
      </button>
    </div>
  </div>

  <section class="card">
    <div class="card-head wd-head">
      <div class="tabs wd-tabs" role="tablist" aria-label="提现状态">
        <button
          v-for="t in TABS"
          :key="t.value"
          class="tab"
          :class="{ 'is-active': activeStatus === t.value }"
          type="button"
          role="tab"
          :aria-selected="activeStatus === t.value"
          @click="pickStatus(t.value)"
        >{{ t.label }}</button>
      </div>
      <span v-if="!canWithdraw" class="perm-note"><MIcon name="shield" />当前角色仅可查看，提现需商家管理员</span>
    </div>

    <div v-if="list.length" class="table-wrap">
      <table class="data" aria-label="提现申请列表">
        <thead>
          <tr>
            <th>申请单号</th>
            <th>申请时间</th>
            <th class="num">提现金额</th>
            <th>收款账户</th>
            <th>状态</th>
            <th>处理说明</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="w in list" :key="w.id">
            <td class="mono wd-no">{{ w.applyNo }}</td>
            <td class="time-cell">{{ formatDateTime(w.createTime) }}</td>
            <td class="num amount">{{ money(w.amount) }}</td>
            <td>
              <span class="acct-name">{{ w.accountName }}</span>
              <em class="acct-sub">{{ w.bankName }} · {{ maskAccount(w.accountNo) }}</em>
            </td>
            <td><span class="pill" :class="WITHDRAWAL_STATUS_TONE[w.status] || 'gray'">{{ WITHDRAWAL_STATUS_LABEL[w.status] || w.status }}</span></td>
            <td class="note-cell">
              <template v-if="w.status === 'REJECTED'">{{ w.rejectReason || '平台已驳回' }}</template>
              <template v-else-if="w.status === 'PAID'">凭证 {{ w.payVoucher || '—' }}</template>
              <template v-else-if="w.status === 'APPROVED'">已审核通过，等待平台打款</template>
              <template v-else>等待平台审核</template>
            </td>
            <td><button class="link-btn" type="button" @click="openDetail(w)">查看</button></td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-else-if="!loading" class="empty">
      <MIcon name="credit-card" />
      <b>暂无提现申请</b>
      <p>可提现余额不低于 ¥1.00 时，点击右上角「申请提现」发起。</p>
    </div>
    <div v-else class="empty"><p>正在加载提现记录…</p></div>

    <div class="card-foot">
      <span class="pager-total">共 {{ total }} 条 · 每页 {{ pageSize }} 条</span>
      <div class="pager">
        <button class="page-btn" type="button" :disabled="page <= 1" aria-label="上一页" @click="go(page - 1)">‹</button>
        <button class="page-btn is-active" type="button" aria-current="page">{{ page }}</button>
        <span class="muted">/ {{ pages }}</span>
        <button class="page-btn" type="button" :disabled="page >= pages" aria-label="下一页" @click="go(page + 1)">›</button>
      </div>
    </div>
  </section>

  <el-dialog v-model="detailOpen" title="提现申请详情" width="min(560px, 94vw)" align-center>
    <template v-if="detail">
      <div class="dt-head">
        <div>
          <div class="dt-no mono">{{ detail.applyNo }}</div>
          <div class="dt-time">申请于 {{ formatDateTime(detail.createTime) }}</div>
        </div>
        <span class="pill" :class="WITHDRAWAL_STATUS_TONE[detail.status] || 'gray'">{{ WITHDRAWAL_STATUS_LABEL[detail.status] || detail.status }}</span>
      </div>
      <div class="dt-amount">
        <span>提现金额</span>
        <b class="num">{{ money(detail.amount) }}</b>
      </div>
      <div class="dt-rows">
        <div><span>开户名</span><b>{{ detail.accountName }}</b></div>
        <div><span>开户银行</span><b>{{ detail.bankName }}</b></div>
        <div><span>收款账号</span><b class="mono">{{ detail.accountNo }}</b></div>
        <div v-if="detail.auditTime"><span>审核时间</span><b>{{ formatDateTime(detail.auditTime) }}</b></div>
        <div v-if="detail.paidTime"><span>打款时间</span><b>{{ formatDateTime(detail.paidTime) }}</b></div>
        <div v-if="detail.payVoucher"><span>打款凭证号</span><b class="mono">{{ detail.payVoucher }}</b></div>
        <div v-if="detail.rejectReason" class="wide danger"><span>驳回原因</span><b>{{ detail.rejectReason }}</b></div>
      </div>
    </template>
    <div v-else class="dt-loading">{{ detailLoading ? '正在加载申请详情…' : '未能加载申请详情' }}</div>
    <template #footer>
      <button class="btn btn-outline btn-sm" type="button" @click="detailOpen = false">关闭</button>
    </template>
  </el-dialog>

  <WithdrawDialog v-model="applyOpen" :available="available" :preset="preset" @submitted="onSubmitted" />
</template>

<style scoped>
.avail-chip { font-size: 12px; color: var(--sub); margin-right: 4px; }
.avail-chip b { color: var(--ink); font-size: 13px; margin-left: 3px; }
.wd-head { align-items: center; gap: 10px; flex-wrap: wrap; }
.wd-tabs { flex-wrap: wrap; }
.wd-tabs .tab { padding: 6px 10px; font-size: 12px; }
.perm-note { margin-left: auto; display: inline-flex; align-items: center; gap: 4px; font-size: 11.5px; color: var(--muted); }
.wd-no { font-size: 12px; white-space: nowrap; }
.time-cell { white-space: nowrap; }
.amount { font-weight: 700; color: var(--ink); }
.acct-name { display: block; font-size: 12.5px; color: var(--ink); }
.acct-sub { display: block; font-style: normal; font-size: 11px; color: var(--muted); margin-top: 2px; white-space: nowrap; }
.note-cell { max-width: 200px; color: var(--sub); font-size: 12px; }
.card-foot { display: flex; align-items: center; gap: 10px; }
.card-foot .pager { margin-left: auto; }
.muted { color: var(--muted); font-size: 12px; }
.dt-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.dt-no { font-size: 14px; font-weight: 700; color: var(--ink); }
.dt-time { font-size: 12px; color: var(--sub); margin-top: 3px; }
.dt-amount { display: flex; align-items: baseline; justify-content: space-between; margin: 14px 0; padding: 12px 14px; background: var(--primary-soft); border-radius: 12px; }
.dt-amount span { font-size: 12px; color: var(--sub); }
.dt-amount b { font-family: var(--font-display); font-size: 26px; color: var(--primary-deep); font-weight: 700; }
.dt-rows { display: flex; flex-direction: column; gap: 8px; font-size: 12.5px; }
.dt-rows > div { display: flex; gap: 12px; }
.dt-rows span { width: 84px; flex: none; color: var(--muted); }
.dt-rows b { color: var(--ink-soft); font-weight: 500; word-break: break-all; }
.dt-rows .danger b { color: var(--danger); }
.dt-loading { color: var(--muted); font-size: 12.5px; padding: 16px 0; text-align: center; }
@media (max-width: 680px) {
  .wd-head { align-items: stretch; flex-direction: column; }
  .wd-tabs { overflow-x: auto; flex-wrap: nowrap; }
  .wd-tabs .tab { flex: none; }
  .perm-note { margin-left: 0; }
  .avail-chip { width: 100%; }
  .card-foot { flex-wrap: wrap; }
  .card-foot .pager { margin-left: 0; }
}
</style>
