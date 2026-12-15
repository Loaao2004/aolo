<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import FinanceSummaryBar from '@/components/FinanceSummaryBar.vue'
import {
  auditSettlement,
  generateSettlements,
  getSettlement,
  listSettlements,
  paySettlement,
  type SettlementBill,
  type SettlementDetail,
} from '@/api/finance'
import { useAuthStore } from '@/stores/auth'
import { useFinanceStore } from '@/stores/finance'

const auth = useAuthStore()
const finance = useFinanceStore()
const canAudit = computed(() => auth.has('platform:settlement:audit'))

const STATUS_LABEL: Record<string, string> = {
  PENDING_AUDIT: '待审核',
  APPROVED: '待打款',
  REJECTED: '已驳回',
  PAID: '已打款',
}
const STATUS_PILL: Record<string, string> = {
  PENDING_AUDIT: 'warn',
  APPROVED: 'primary',
  REJECTED: 'danger',
  PAID: 'success',
}
const STATUS_TABS = [
  { key: '', label: '全部' },
  { key: 'PENDING_AUDIT', label: '待审核' },
  { key: 'APPROVED', label: '待打款' },
  { key: 'REJECTED', label: '已驳回' },
  { key: 'PAID', label: '已打款' },
]
const COUNT_KEYS = ['PENDING_AUDIT', 'APPROVED', 'REJECTED', 'PAID']

const status = ref('')
const merchantId = ref('')
const keyword = ref('')
const periodStart = ref('')
const periodEnd = ref('')
const merchantOptions = ref<{ id: number; name: string }[]>([])
const loading = ref(false)
const rows = ref<SettlementBill[]>([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const counts = reactive<Record<string, number>>({ '': 0, PENDING_AUDIT: 0, APPROVED: 0, REJECTED: 0, PAID: 0 })

const totalPages = computed(() => Math.max(1, Math.ceil(page.total / page.pageSize)))

/* ---------- 生成结算单弹窗 ---------- */
const gen = reactive({ open: false, loading: false, periodStart: '', periodEnd: '' })

/* ---------- 审核弹窗 ---------- */
const audit = reactive({
  open: false,
  loading: false,
  action: 'APPROVE' as 'APPROVE' | 'REJECT',
  remark: '',
  row: null as SettlementBill | null,
})

/* ---------- 打款弹窗 ---------- */
const pay = reactive({
  open: false,
  loading: false,
  voucherNo: '',
  remark: '',
  row: null as SettlementBill | null,
})

/* ---------- 详情抽屉 ---------- */
const drawer = reactive({
  open: false,
  loading: false,
  detail: null as SettlementDetail | null,
})

const itemTotals = computed(() => {
  const items = drawer.detail?.items ?? []
  return items.reduce(
    (acc, item) => {
      acc.order += Number(item.orderAmount || 0)
      acc.commission += Number(item.commissionAmount || 0)
      acc.settle += Number(item.settlementAmount || 0)
      return acc
    },
    { order: 0, commission: 0, settle: 0 },
  )
})

function money(value?: number | null) {
  return Number(value ?? 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function formatFull(value?: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function shortMoment(value?: string | null) {
  return value ? value.replace('T', ' ').slice(5, 16) : '—'
}

function isoDate(d: Date) {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

/** 默认账期：上一个完整自然周（周一 ~ 周日） */
function defaultPeriod() {
  const now = new Date()
  const weekday = (now.getDay() + 6) % 7
  const thisMonday = new Date(now.getFullYear(), now.getMonth(), now.getDate() - weekday)
  const start = new Date(thisMonday)
  start.setDate(thisMonday.getDate() - 7)
  const end = new Date(start)
  end.setDate(start.getDate() + 6)
  return { start: isoDate(start), end: isoDate(end) }
}

function auditTip(row: SettlementBill) {
  if (!canAudit.value) return '当前角色无 platform:settlement:audit 权限'
  return row.status === 'PENDING_AUDIT' ? '审核通过或驳回' : '确认已线下打款并录入凭证'
}

/** 商家下拉：从结算单里归纳去重（不依赖额外的商家接口，审核专员角色也可用） */
async function loadMerchantOptions() {
  try {
    const result = await listSettlements({ pageNum: 1, pageSize: 100 })
    const map = new Map<number, string>()
    ;(result.list ?? []).forEach((bill) => {
      if (!map.has(bill.merchantId)) map.set(bill.merchantId, bill.merchantName || `商家 #${bill.merchantId}`)
    })
    merchantOptions.value = [...map.entries()]
      .map(([id, name]) => ({ id, name }))
      .sort((a, b) => a.name.localeCompare(b.name, 'zh-Hans-CN'))
  } catch {
    /* 下拉失败不影响筛选 */
  }
}

async function loadCounts() {
  try {
    const results = await Promise.all(
      COUNT_KEYS.map((key) => listSettlements({ status: key, pageNum: 1, pageSize: 1 })),
    )
    let all = 0
    results.forEach((res, index) => {
      const total = res.total ?? 0
      counts[COUNT_KEYS[index]] = total
      all += total
    })
    counts[''] = all
  } catch {
    /* 计数失败不阻塞列表 */
  }
}

async function load() {
  loading.value = true
  try {
    const result = await listSettlements({
      status: status.value || undefined,
      merchantId: merchantId.value ? Number(merchantId.value) : undefined,
      keyword: keyword.value.trim() || undefined,
      periodStart: periodStart.value || undefined,
      periodEnd: periodEnd.value || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = result.list ?? []
    page.total = result.total ?? 0
  } finally {
    loading.value = false
  }
}

async function refreshAll() {
  await Promise.all([loadCounts(), load(), finance.load(true).catch(() => undefined)])
}

function pickTab(key: string) {
  status.value = key
  page.pageNum = 1
  load()
}

function query() {
  if (periodStart.value && periodEnd.value && periodStart.value > periodEnd.value) {
    ElMessage.warning('账期开始日期不能晚于结束日期')
    return
  }
  page.pageNum = 1
  load()
}

function reset() {
  status.value = ''
  merchantId.value = ''
  keyword.value = ''
  periodStart.value = ''
  periodEnd.value = ''
  page.pageNum = 1
  load()
}

function goPage(next: number) {
  if (next < 1 || next > totalPages.value) return
  page.pageNum = next
  load()
}

/* ---------- 生成结算单 ---------- */
function openGenerate() {
  const preset = defaultPeriod()
  gen.periodStart = preset.start
  gen.periodEnd = preset.end
  gen.open = true
}

async function submitGenerate() {
  if (gen.loading) return
  if (!gen.periodStart || !gen.periodEnd) {
    ElMessage.warning('请选择完整的账期区间')
    return
  }
  if (gen.periodStart > gen.periodEnd) {
    ElMessage.warning('账期开始日期不能晚于结束日期')
    return
  }
  gen.loading = true
  try {
    const created = await generateSettlements({ periodStart: gen.periodStart, periodEnd: gen.periodEnd })
    if (created > 0) {
      ElMessage.success(`已生成 ${created} 张结算单，请逐张审核`)
    } else {
      ElMessage.info('该账期没有可结算的订单（需子订单已完成、佣金待结算且无进行中售后）')
    }
    gen.open = false
    await Promise.all([refreshAll(), loadMerchantOptions()])
  } catch {
    /* 拦截器已提示 */
  } finally {
    gen.loading = false
  }
}

/* ---------- 审核 ---------- */
function openAudit(row: SettlementBill) {
  audit.row = row
  audit.action = 'APPROVE'
  audit.remark = ''
  audit.open = true
}

async function submitAudit() {
  const row = audit.row
  if (!row || audit.loading) return
  const text = audit.remark.trim()
  if (audit.action === 'REJECT' && text.length < 2) {
    ElMessage.warning('驳回必须填写原因（至少 2 个字）')
    return
  }
  if (text.length > 200) {
    ElMessage.warning('审核备注不能超过 200 字')
    return
  }
  const label = audit.action === 'APPROVE' ? '通过' : '驳回'
  try {
    await ElMessageBox.confirm(
      audit.action === 'APPROVE'
        ? `通过结算单 ${row.billNo}（应结 ¥${money(row.payableAmount)}）？通过后进入待打款。`
        : `驳回结算单 ${row.billNo}？驳回后明细回退为待结算（PENDING），可重新生成。`,
      `审核结算单 · ${label}`,
      {
        confirmButtonText: `确认${label}`,
        cancelButtonText: '取消',
        type: audit.action === 'REJECT' ? 'warning' : 'info',
      },
    )
  } catch {
    return
  }
  audit.loading = true
  try {
    await auditSettlement(row.id, { action: audit.action, remark: text || undefined })
    ElMessage.success(audit.action === 'APPROVE' ? '已通过审核，等待打款' : '已驳回，明细已回退')
    audit.open = false
    await refreshAll()
  } catch {
    /* 拦截器已提示 */
  } finally {
    audit.loading = false
  }
}

/* ---------- 打款 ---------- */
function openPay(row: SettlementBill) {
  pay.row = row
  pay.voucherNo = ''
  pay.remark = ''
  pay.open = true
}

async function submitPay() {
  const row = pay.row
  if (!row || pay.loading) return
  const voucher = pay.voucherNo.trim()
  if (!voucher) {
    ElMessage.warning('请填写打款凭证号')
    return
  }
  if (voucher.length > 100) {
    ElMessage.warning('打款凭证号不能超过 100 位')
    return
  }
  const remark = pay.remark.trim()
  if (remark.length > 200) {
    ElMessage.warning('打款备注不能超过 200 字')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认结算单 ${row.billNo} 已线下打款 ¥${money(row.payableAmount)}？确认后商家余额入账、写资金流水并通知商家，不可撤回。`,
      '确认打款',
      { confirmButtonText: '确认打款', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  pay.loading = true
  try {
    await paySettlement(row.id, { voucherNo: voucher, remark: remark || undefined })
    ElMessage.success('已确认打款，商家余额已入账')
    pay.open = false
    await refreshAll()
  } catch {
    /* 拦截器已提示 */
  } finally {
    pay.loading = false
  }
}

/* ---------- 详情 ---------- */
async function openDetail(row: SettlementBill) {
  drawer.open = true
  drawer.loading = true
  drawer.detail = null
  try {
    drawer.detail = await getSettlement(row.id)
  } catch {
    ElMessage.error('结算单详情加载失败')
  } finally {
    drawer.loading = false
  }
}

onMounted(async () => {
  await Promise.all([loadCounts(), load().catch(() => undefined), loadMerchantOptions()])
  try {
    await finance.load(true)
  } catch {
    /* 汇总失败不阻塞列表 */
  }
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">结算管理</h1>
        <p class="page-desc">
          按账期汇总已完成订单的佣金与商家应结金额；审核通过后人工确认打款，入账商家余额并触发站内通知。
        </p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-outline btn-sm" type="button" :disabled="loading" @click="refreshAll">
          <AppIcon name="rotate-cw" :size="14" />刷新
        </button>
        <button
          class="btn btn-primary btn-sm"
          :class="{ 'is-disabled': !canAudit }"
          :aria-disabled="!canAudit"
          :data-tip="canAudit ? undefined : '需要权限 platform:settlement:audit'"
          type="button"
          @click="canAudit && openGenerate()"
        >
          <AppIcon name="plus" :size="14" />生成结算单
        </button>
      </div>
    </div>

    <section class="card" aria-labelledby="settlement-title">
      <div class="card-head">
        <h2 id="settlement-title" class="card-title">结算单 <span>商家 × 账期 · 同商家同账期唯一</span></h2>
        <span class="tag">演示环境 · 人工确认打款</span>
      </div>

      <FinanceSummaryBar highlight="settlement" />

      <div class="toolbar settle-toolbar">
        <div class="tabs" role="tablist" aria-label="结算单状态">
          <button
            v-for="tab in STATUS_TABS"
            :key="tab.key"
            class="tab"
            :class="{ 'is-active': status === tab.key }"
            type="button"
            role="tab"
            :aria-selected="status === tab.key"
            @click="pickTab(tab.key)"
          >
            {{ tab.label }}<em>{{ counts[tab.key] ?? 0 }}</em>
          </button>
        </div>
      </div>

      <div class="filter-bar">
        <span class="filter-label">账期</span>
        <input v-model="periodStart" class="input date-input" type="date" aria-label="账期开始日期" />
        <span class="muted" style="font-size: 11px">至</span>
        <input v-model="periodEnd" class="input date-input" type="date" aria-label="账期结束日期" />
        <span class="divider" aria-hidden="true" />
        <div class="select-wrap merchant-select">
          <select v-model="merchantId" class="select" aria-label="商家">
            <option value="">全部商家</option>
            <option v-for="item in merchantOptions" :key="item.id" :value="String(item.id)">{{ item.name }}</option>
          </select>
        </div>
        <span class="divider" aria-hidden="true" />
        <label class="search-field" style="width: 170px">
          <AppIcon name="search" :size="14" />
          <input
            v-model="keyword"
            type="search"
            placeholder="结算单号 BILL…"
            aria-label="结算单号"
            @keyup.enter="query"
          />
        </label>
        <div class="toolbar-end">
          <button class="btn btn-ghost btn-sm" type="button" @click="reset">重置</button>
          <button class="btn btn-primary btn-sm" type="button" @click="query">查询</button>
        </div>
      </div>

      <div class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th>结算单号</th>
              <th>商家</th>
              <th>账期</th>
              <th class="num col-hide-md">订单数</th>
              <th class="num col-hide-md">订单额</th>
              <th class="num">佣金</th>
              <th class="num col-hide-md">调整</th>
              <th class="num">应结金额</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody v-if="rows.length">
            <tr v-for="row in rows" :key="row.id">
              <td class="no-wrap">
                <span class="mono">{{ row.billNo }}</span>
                <span class="sub">{{ shortMoment(row.createTime) }} 生成</span>
              </td>
              <td class="no-wrap">
                {{ row.merchantName || `商家 #${row.merchantId}` }}
                <span class="sub mono">#{{ row.merchantId }}</span>
              </td>
              <td class="no-wrap">
                <span class="mono period-cell">{{ row.periodStart }} ~ {{ row.periodEnd }}</span>
                <span class="sub period-sub">{{ row.orderCount }} 笔 · 订单额 ¥{{ money(row.orderAmount) }}</span>
              </td>
              <td class="num col-hide-md">{{ row.orderCount }}</td>
              <td class="num col-hide-md"><span class="cur">¥</span>{{ money(row.orderAmount) }}</td>
              <td class="num">¥{{ money(row.commissionAmount) }}</td>
              <td class="num col-hide-md">
                <span v-if="Number(row.adjustmentAmount) !== 0" style="color: var(--danger)">
                  ¥{{ money(row.adjustmentAmount) }}
                </span>
                <span v-else class="muted">—</span>
              </td>
              <td class="num amount"><span class="cur">¥</span>{{ money(row.payableAmount) }}</td>
              <td class="no-wrap">
                <span class="pill" :class="STATUS_PILL[row.status] || 'gray'">
                  {{ STATUS_LABEL[row.status] || row.status }}
                </span>
              </td>
              <td class="no-wrap">
                <div class="row-actions">
                  <button
                    v-if="row.status === 'PENDING_AUDIT'"
                    class="link-btn"
                    :class="{ 'is-disabled': !canAudit }"
                    :aria-disabled="!canAudit"
                    :data-tip="auditTip(row)"
                    type="button"
                    @click="canAudit && openAudit(row)"
                  >
                    审核
                  </button>
                  <button
                    v-else-if="row.status === 'APPROVED'"
                    class="link-btn"
                    :class="{ 'is-disabled': !canAudit }"
                    :aria-disabled="!canAudit"
                    :data-tip="auditTip(row)"
                    type="button"
                    @click="canAudit && openPay(row)"
                  >
                    打款
                  </button>
                  <button class="link-btn muted" type="button" @click="openDetail(row)">详情</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
        <div v-if="!rows.length" class="empty">
          <AppIcon name="inbox" :size="32" />
          <b>{{ loading ? '加载中…' : '没有符合条件的结算单' }}</b>
          <p>调整筛选条件，或按账期生成新的结算单。</p>
        </div>
      </div>

      <div class="card-foot">
        <span class="pager-total">共 {{ page.total }} 张 · 每页 {{ page.pageSize }} 张</span>
        <div class="pager">
          <button class="page-btn" type="button" :disabled="page.pageNum <= 1" aria-label="上一页" @click="goPage(page.pageNum - 1)">
            上一页
          </button>
          <button class="page-btn is-active" type="button" aria-current="page">{{ page.pageNum }} / {{ totalPages }}</button>
          <button
            class="page-btn"
            type="button"
            :disabled="page.pageNum >= totalPages"
            aria-label="下一页"
            @click="goPage(page.pageNum + 1)"
          >
            下一页
          </button>
        </div>
      </div>
    </section>

    <!-- 生成结算单 -->
    <el-dialog v-model="gen.open" title="生成结算单" width="480px" :close-on-click-modal="false">
      <div class="dialog-body">
        <p class="dialog-lead">
          选择账期区间（建议按自然周：周一至周日）。同商家同账期幂等跳过；已驳回的结算单会在原账期重新生成。
        </p>
        <div class="form-grid" style="margin-top: 12px">
          <div class="field">
            <label for="gen-start">账期开始 <em>*</em></label>
            <input id="gen-start" v-model="gen.periodStart" class="input" type="date" />
          </div>
          <div class="field">
            <label for="gen-end">账期结束 <em>*</em></label>
            <input id="gen-end" v-model="gen.periodEnd" class="input" type="date" />
          </div>
        </div>
        <div class="dialog-note">
          <AppIcon name="info" :size="13" />
          仅汇总「子订单已完成、佣金待结算（PENDING）且无进行中售后」的明细；账期按确认收货时间（缺省更新时间）落入区间。
        </div>
        <div class="dialog-actions">
          <button class="btn btn-outline" type="button" @click="gen.open = false">取消</button>
          <button class="btn btn-primary" type="button" :disabled="gen.loading" @click="submitGenerate">
            {{ gen.loading ? '生成中…' : '生成结算单' }}
          </button>
        </div>
      </div>
    </el-dialog>

    <!-- 审核结算单 -->
    <el-dialog
      v-model="audit.open"
      :title="audit.action === 'REJECT' ? '驳回结算单' : '审核结算单'"
      width="520px"
      :close-on-click-modal="false"
    >
      <div v-if="audit.row" class="dialog-body">
        <div class="brief-box">
          <div>
            <span class="mono strong">{{ audit.row.billNo }}</span>
            <span class="sub">{{ audit.row.merchantName || `商家 #${audit.row.merchantId}` }} · {{ audit.row.orderCount }} 笔</span>
          </div>
          <div class="brief-amount">
            <span>应结金额</span>
            <b class="num">¥{{ money(audit.row.payableAmount) }}</b>
          </div>
        </div>
        <div class="field" style="margin-top: 14px">
          <label>审核结论 <em>*</em></label>
          <div class="radio-row" style="margin-top: 4px">
            <label class="radio-card" :class="{ 'is-active': audit.action === 'APPROVE' }">
              <input v-model="audit.action" type="radio" value="APPROVE" /> 通过 · 进入待打款
            </label>
            <label class="radio-card" :class="{ 'is-active': audit.action === 'REJECT' }">
              <input v-model="audit.action" type="radio" value="REJECT" /> 驳回 · 明细回退
            </label>
          </div>
        </div>
        <div class="field" style="margin-top: 12px">
          <label for="settle-audit-remark">
            审核备注
            <span class="muted">{{ audit.action === 'REJECT' ? '（驳回必填，≤200 字）' : '（选填，≤200 字）' }}</span>
          </label>
          <textarea
            id="settle-audit-remark"
            v-model="audit.remark"
            class="textarea"
            maxlength="200"
            style="min-height: 72px"
            :placeholder="audit.action === 'REJECT' ? '写明驳回原因，便于商家核对与重新生成' : '例如：账期与明细核对无误'"
          />
        </div>
        <div class="dialog-note" :class="{ 'is-danger': audit.action === 'REJECT' }">
          <AppIcon :name="audit.action === 'REJECT' ? 'alert-triangle' : 'info'" :size="13" />
          {{
            audit.action === 'REJECT'
              ? '驳回后明细佣金回退为待结算（PENDING）并清空该单明细，可重新生成结算单。'
              : '通过后进入待打款；确认打款时才会入账商家余额并通知商家。'
          }}
        </div>
        <div class="dialog-actions">
          <button class="btn btn-outline" type="button" @click="audit.open = false">取消</button>
          <button
            class="btn"
            :class="audit.action === 'REJECT' ? 'btn-outline danger' : 'btn-primary'"
            type="button"
            :disabled="audit.loading"
            @click="submitAudit"
          >
            {{ audit.loading ? '提交中…' : audit.action === 'REJECT' ? '确认驳回' : '确认通过' }}
          </button>
        </div>
      </div>
    </el-dialog>

    <!-- 确认打款 -->
    <el-dialog v-model="pay.open" title="确认打款" width="500px" :close-on-click-modal="false">
      <div v-if="pay.row" class="dialog-body">
        <div class="brief-box">
          <div>
            <span class="mono strong">{{ pay.row.billNo }}</span>
            <span class="sub">{{ pay.row.merchantName || `商家 #${pay.row.merchantId}` }} · {{ pay.row.periodStart }} ~ {{ pay.row.periodEnd }}</span>
          </div>
          <div class="brief-amount">
            <span>应结金额</span>
            <b class="num">¥{{ money(pay.row.payableAmount) }}</b>
          </div>
        </div>
        <div class="field" style="margin-top: 14px">
          <label for="pay-voucher">打款凭证号 <em>*</em></label>
          <input
            id="pay-voucher"
            v-model="pay.voucherNo"
            class="input"
            maxlength="100"
            placeholder="例如：BANK-20261215-001"
            @keyup.enter="submitPay"
          />
        </div>
        <div class="field" style="margin-top: 12px">
          <label for="pay-remark">打款备注 <span class="muted">（选填，≤200 字）</span></label>
          <textarea
            id="pay-remark"
            v-model="pay.remark"
            class="textarea"
            maxlength="200"
            style="min-height: 64px"
            placeholder="付款账户、流水摘要等"
          />
        </div>
        <div class="dialog-note">
          <AppIcon name="alert-triangle" :size="13" />
          演示环境为人工确认打款，不接真实银行 / 微信付款；确认后结算单置为已打款、商家余额入账、写资金流水并发送站内通知，不可撤回。
        </div>
        <div class="dialog-actions">
          <button class="btn btn-outline" type="button" @click="pay.open = false">取消</button>
          <button class="btn btn-primary" type="button" :disabled="pay.loading" @click="submitPay">
            {{ pay.loading ? '提交中…' : '确认打款' }}
          </button>
        </div>
      </div>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer v-model="drawer.open" size="660px" :title="drawer.detail?.billNo || '结算单详情'">
      <div v-loading="drawer.loading" style="min-height: 200px">
        <template v-if="drawer.detail">
          <div class="drawer-block">
            <div class="drawer-label"><AppIcon name="file-text" :size="13" />结算单信息</div>
            <dl class="kv-list" style="grid-template-columns: 86px minmax(0, 1fr)">
              <dt>状态</dt>
              <dd>
                <span class="pill" :class="STATUS_PILL[drawer.detail.status] || 'gray'">
                  {{ STATUS_LABEL[drawer.detail.status] || drawer.detail.status }}
                </span>
              </dd>
              <dt>商家</dt>
              <dd>{{ drawer.detail.merchantName || `商家 #${drawer.detail.merchantId}` }} <span class="mono muted">#{{ drawer.detail.merchantId }}</span></dd>
              <dt>账期</dt>
              <dd class="num">{{ drawer.detail.periodStart }} ~ {{ drawer.detail.periodEnd }}</dd>
              <dt>生成时间</dt>
              <dd class="num">{{ formatFull(drawer.detail.createTime) }}</dd>
              <dt>订单数</dt>
              <dd class="num">{{ drawer.detail.orderCount }} 笔</dd>
              <dt>订单金额</dt>
              <dd class="num">¥{{ money(drawer.detail.orderAmount) }}</dd>
              <dt>平台佣金</dt>
              <dd class="num">¥{{ money(drawer.detail.commissionAmount) }}</dd>
              <dt>商家应结</dt>
              <dd class="num">¥{{ money(drawer.detail.settlementAmount) }}</dd>
              <dt>调整金额</dt>
              <dd class="num">¥{{ money(drawer.detail.adjustmentAmount) }}</dd>
              <dt>应打款金额</dt>
              <dd class="num"><b>¥{{ money(drawer.detail.payableAmount) }}</b></dd>
              <template v-if="drawer.detail.auditTime">
                <dt>审核时间</dt>
                <dd class="num">{{ formatFull(drawer.detail.auditTime) }}</dd>
              </template>
              <template v-if="drawer.detail.auditRemark">
                <dt>审核备注</dt>
                <dd>{{ drawer.detail.auditRemark }}</dd>
              </template>
              <template v-if="drawer.detail.paidTime">
                <dt>打款时间</dt>
                <dd class="num">{{ formatFull(drawer.detail.paidTime) }}</dd>
              </template>
              <template v-if="drawer.detail.payVoucher">
                <dt>打款凭证</dt>
                <dd class="mono">{{ drawer.detail.payVoucher }}</dd>
              </template>
            </dl>
          </div>

          <div class="drawer-block">
            <div class="drawer-label">
              <AppIcon name="file-text" :size="13" />结算明细 · {{ drawer.detail.items?.length ?? 0 }} 笔
            </div>
            <div v-if="drawer.detail.items?.length" class="table-wrap">
              <table class="data item-table">
                <thead>
                  <tr>
                    <th>子订单号</th>
                    <th class="num">订单金额</th>
                    <th class="num">佣金</th>
                    <th class="num">应结</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in drawer.detail.items" :key="item.id">
                    <td class="mono">{{ item.orderSubNo || `#${item.orderSubId}` }}</td>
                    <td class="num">¥{{ money(item.orderAmount) }}</td>
                    <td class="num">¥{{ money(item.commissionAmount) }}</td>
                    <td class="num amount">¥{{ money(item.settlementAmount) }}</td>
                  </tr>
                </tbody>
                <tfoot>
                  <tr>
                    <td>合计</td>
                    <td class="num">¥{{ money(itemTotals.order) }}</td>
                    <td class="num">¥{{ money(itemTotals.commission) }}</td>
                    <td class="num amount">¥{{ money(itemTotals.settle) }}</td>
                  </tr>
                </tfoot>
              </table>
            </div>
            <div v-else class="panel-note plain">
              <AppIcon name="info" :size="12" />
              该结算单暂无明细（已驳回的结算单明细已回退为待结算，可重新生成）。
            </div>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.date-input {
  width: 148px;
}

.merchant-select .select {
  max-width: 150px;
}

.settle-toolbar {
  padding-bottom: 0;
  border-bottom: 0;
}

.settle-toolbar + .filter-bar {
  border-top: 0;
}

.period-cell {
  font-size: 11.5px;
}

.period-sub {
  display: none;
  margin-top: 1px;
}

@media (max-width: 1279px) {
  .period-sub {
    display: block;
  }
}

.link-btn.is-disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.dialog-body {
  font-size: 12.5px;
}

.dialog-lead {
  margin: 0;
  color: var(--sub);
  font-size: 12px;
  line-height: 1.7;
}

.brief-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 13px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface-warm);
}

.brief-box .mono {
  display: block;
  font-size: 12.5px;
}

.brief-box .sub {
  display: block;
  margin-top: 2px;
  font-size: 11px;
}

.brief-amount {
  text-align: right;
  flex: none;
}

.brief-amount span {
  display: block;
  font-size: 10.5px;
  color: var(--muted);
}

.brief-amount b {
  font-family: var(--font-display);
  font-size: 19px;
  font-weight: 700;
}

.strong {
  font-weight: 600;
  color: var(--ink);
}

.dialog-note {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: 12px;
  padding: 9px 11px;
  border: 1px solid #efdfbd;
  border-radius: var(--radius-sm);
  background: var(--warning-soft);
  color: var(--warning);
  font-size: 11px;
  line-height: 1.65;
}

.dialog-note.is-danger {
  border-color: #f0cdc7;
  background: var(--danger-soft);
  color: var(--danger);
}

.dialog-note .ic {
  margin-top: 2px;
}

.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}

.item-table tfoot td {
  border-top: 1px solid var(--border);
  background: var(--surface-warm);
  font-weight: 600;
}

.panel-note.plain {
  margin: 0;
  border: 1px solid var(--border);
  background: var(--surface-warm);
  color: var(--sub);
}

@media (max-width: 680px) {
  .date-input {
    width: 100%;
  }
}
</style>
