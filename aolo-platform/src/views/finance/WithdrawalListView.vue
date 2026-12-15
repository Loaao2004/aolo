<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import FinanceSummaryBar from '@/components/FinanceSummaryBar.vue'
import {
  auditWithdrawal,
  getWithdrawal,
  listWithdrawals,
  payWithdrawal,
  type WithdrawalApply,
} from '@/api/finance'
import { useAuthStore } from '@/stores/auth'
import { useFinanceStore } from '@/stores/finance'

const auth = useAuthStore()
const finance = useFinanceStore()
const canAudit = computed(() => auth.has('platform:withdrawal:audit'))

const STATUS_LABEL: Record<string, string> = {
  PENDING: '待审核',
  APPROVED: '待打款',
  PAID: '已打款',
  REJECTED: '已驳回',
}
const STATUS_PILL: Record<string, string> = {
  PENDING: 'warn',
  APPROVED: 'primary',
  PAID: 'success',
  REJECTED: 'danger',
}
const STATUS_TABS = [
  { key: '', label: '全部' },
  { key: 'PENDING', label: '待审核' },
  { key: 'APPROVED', label: '待打款' },
  { key: 'PAID', label: '已打款' },
  { key: 'REJECTED', label: '已驳回' },
]
const COUNT_KEYS = ['PENDING', 'APPROVED', 'PAID', 'REJECTED']

const status = ref('')
const keyword = ref('')
const loading = ref(false)
const rows = ref<WithdrawalApply[]>([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const counts = reactive<Record<string, number>>({ '': 0, PENDING: 0, APPROVED: 0, PAID: 0, REJECTED: 0 })

const totalPages = computed(() => Math.max(1, Math.ceil(page.total / page.pageSize)))

const audit = reactive({
  open: false,
  loading: false,
  action: 'APPROVE' as 'APPROVE' | 'REJECT',
  remark: '',
  row: null as WithdrawalApply | null,
})

const pay = reactive({
  open: false,
  loading: false,
  voucherNo: '',
  remark: '',
  row: null as WithdrawalApply | null,
})

const drawer = reactive({
  open: false,
  loading: false,
  detail: null as WithdrawalApply | null,
})

function money(value?: number | null) {
  return Number(value ?? 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function formatFull(value?: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

/** 收款账号脱敏展示（详情抽屉可看完整账号用于线下打款核对） */
function maskAccount(value?: string | null) {
  if (!value) return '—'
  const text = String(value)
  if (text.length <= 4) return text
  return `${text.slice(0, 3)}****${text.slice(-4)}`
}

function auditTip(row: WithdrawalApply) {
  if (!canAudit.value) return '当前角色无 platform:withdrawal:audit 权限'
  return row.status === 'PENDING' ? '审核通过或驳回' : '确认已线下打款并录入凭证'
}

async function loadCounts() {
  try {
    const results = await Promise.all(
      COUNT_KEYS.map((key) => listWithdrawals({ status: key, pageNum: 1, pageSize: 1 })),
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
    const result = await listWithdrawals({
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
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
  page.pageNum = 1
  load()
}

function reset() {
  status.value = ''
  keyword.value = ''
  page.pageNum = 1
  load()
}

function goPage(next: number) {
  if (next < 1 || next > totalPages.value) return
  page.pageNum = next
  load()
}

function openAudit(row: WithdrawalApply) {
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
        ? `通过提现申请 ${row.applyNo}（¥${money(row.amount)}）？通过后进入待打款。`
        : `驳回提现申请 ${row.applyNo}？驳回后冻结金额 ¥${money(row.amount)} 将退回商家可提现余额。`,
      `审核提现申请 · ${label}`,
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
    await auditWithdrawal(row.id, { action: audit.action, remark: text || undefined })
    ElMessage.success(
      audit.action === 'APPROVE' ? '已通过审核，等待打款' : '已驳回，冻结金额已退回商家可提现余额',
    )
    audit.open = false
    await refreshAll()
  } catch {
    /* 拦截器已提示 */
  } finally {
    audit.loading = false
  }
}

function openPay(row: WithdrawalApply) {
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
      `确认提现申请 ${row.applyNo} 已线下打款 ¥${money(row.amount)} 至「${row.accountName} · ${row.bankName} ${maskAccount(row.accountNo)}」？确认后不可撤回。`,
      '确认打款',
      { confirmButtonText: '确认打款', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  pay.loading = true
  try {
    await payWithdrawal(row.id, { voucherNo: voucher, remark: remark || undefined })
    ElMessage.success('已确认打款，提现完成')
    pay.open = false
    await refreshAll()
  } catch {
    /* 拦截器已提示 */
  } finally {
    pay.loading = false
  }
}

async function openDetail(row: WithdrawalApply) {
  drawer.open = true
  drawer.loading = true
  drawer.detail = null
  try {
    drawer.detail = await getWithdrawal(row.id)
  } catch {
    ElMessage.error('提现详情加载失败')
  } finally {
    drawer.loading = false
  }
}

onMounted(async () => {
  await Promise.all([loadCounts(), load().catch(() => undefined)])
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
        <h1 class="page-title">提现审核</h1>
        <p class="page-desc">
          审核商家提现申请并确认打款；驳回后冻结金额自动退回可提现余额，每个节点都会发送站内通知。
        </p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-outline btn-sm" type="button" :disabled="loading" @click="refreshAll">
          <AppIcon name="rotate-cw" :size="14" />刷新
        </button>
      </div>
    </div>

    <section class="card" aria-labelledby="withdrawal-title">
      <div class="card-head">
        <h2 id="withdrawal-title" class="card-title">提现申请 <span>审核通过 → 人工确认打款</span></h2>
        <span class="tag">演示环境 · 人工确认打款</span>
      </div>

      <FinanceSummaryBar highlight="withdrawal" />

      <div class="toolbar wd-toolbar">
        <div class="tabs" role="tablist" aria-label="提现申请状态">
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
        <label class="search-field" style="width: 230px">
          <AppIcon name="search" :size="14" />
          <input
            v-model="keyword"
            type="search"
            placeholder="申请单号 WD…"
            aria-label="提现申请单号"
            @keyup.enter="query"
          />
        </label>
        <div class="toolbar-end">
          <span class="muted" style="font-size: 11px">按申请时间倒序</span>
          <button class="btn btn-ghost btn-sm" type="button" @click="reset">重置</button>
          <button class="btn btn-primary btn-sm" type="button" @click="query">查询</button>
        </div>
      </div>

      <div class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th>申请单号</th>
              <th>商家</th>
              <th class="num">金额</th>
              <th>收款账户</th>
              <th>状态</th>
              <th class="col-hide-md">申请时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody v-if="rows.length">
            <tr v-for="row in rows" :key="row.id">
              <td class="no-wrap">
                <span class="mono">{{ row.applyNo }}</span>
              </td>
              <td class="no-wrap">
                {{ row.merchantName || `商家 #${row.merchantId}` }}
                <span class="sub mono">#{{ row.merchantId }}</span>
              </td>
              <td class="num amount"><span class="cur">¥</span>{{ money(row.amount) }}</td>
              <td class="no-wrap">
                {{ row.accountName }}
                <span class="sub">{{ row.bankName }} · {{ maskAccount(row.accountNo) }}</span>
              </td>
              <td class="no-wrap">
                <span class="pill" :class="STATUS_PILL[row.status] || 'gray'">
                  {{ STATUS_LABEL[row.status] || row.status }}
                </span>
              </td>
              <td class="time-cell num col-hide-md">{{ formatFull(row.createTime) }}</td>
              <td class="no-wrap">
                <div class="row-actions">
                  <button
                    v-if="row.status === 'PENDING'"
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
          <AppIcon name="bank" :size="32" />
          <b>{{ loading ? '加载中…' : '暂无提现申请' }}</b>
          <p>商家在资金中心提交提现申请后会出现在这里。</p>
        </div>
      </div>

      <div class="card-foot">
        <span class="pager-total">共 {{ page.total }} 笔 · 每页 {{ page.pageSize }} 笔</span>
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

    <!-- 审核提现 -->
    <el-dialog
      v-model="audit.open"
      :title="audit.action === 'REJECT' ? '驳回提现申请' : '审核提现申请'"
      width="520px"
      :close-on-click-modal="false"
    >
      <div v-if="audit.row" class="dialog-body">
        <div class="brief-box">
          <div>
            <span class="mono strong">{{ audit.row.applyNo }}</span>
            <span class="sub">{{ audit.row.merchantName || `商家 #${audit.row.merchantId}` }} · {{ audit.row.accountName }}</span>
          </div>
          <div class="brief-amount">
            <span>申请金额</span>
            <b class="num">¥{{ money(audit.row.amount) }}</b>
          </div>
        </div>
        <dl class="kv-list brief-kv">
          <dt>开户行</dt>
          <dd>{{ audit.row.bankName }}</dd>
          <dt>收款账号</dt>
          <dd class="mono">{{ audit.row.accountNo }}</dd>
          <dt>申请时间</dt>
          <dd class="num">{{ formatFull(audit.row.createTime) }}</dd>
        </dl>
        <div class="field" style="margin-top: 12px">
          <label>审核结论 <em>*</em></label>
          <div class="radio-row" style="margin-top: 4px">
            <label class="radio-card" :class="{ 'is-active': audit.action === 'APPROVE' }">
              <input v-model="audit.action" type="radio" value="APPROVE" /> 通过 · 进入待打款
            </label>
            <label class="radio-card" :class="{ 'is-active': audit.action === 'REJECT' }">
              <input v-model="audit.action" type="radio" value="REJECT" /> 驳回 · 解冻退回余额
            </label>
          </div>
        </div>
        <div class="field" style="margin-top: 12px">
          <label for="wd-audit-remark">
            审核备注
            <span class="muted">{{ audit.action === 'REJECT' ? '（驳回必填，≤200 字）' : '（选填，≤200 字）' }}</span>
          </label>
          <textarea
            id="wd-audit-remark"
            v-model="audit.remark"
            class="textarea"
            maxlength="200"
            style="min-height: 72px"
            :placeholder="audit.action === 'REJECT' ? '写明驳回原因，商家可见' : '例如：账户信息核对无误'"
          />
        </div>
        <div class="dialog-note" :class="{ 'is-danger': audit.action === 'REJECT' }">
          <AppIcon :name="audit.action === 'REJECT' ? 'alert-triangle' : 'info'" :size="13" />
          {{
            audit.action === 'REJECT'
              ? '驳回后冻结金额退回商家可提现余额，并写入资金流水、发送站内通知。'
              : '通过后进入待打款；确认打款时才会扣减冻结金额并累计已提现。'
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
            <span class="mono strong">{{ pay.row.applyNo }}</span>
            <span class="sub">{{ pay.row.merchantName || `商家 #${pay.row.merchantId}` }}</span>
          </div>
          <div class="brief-amount">
            <span>打款金额</span>
            <b class="num">¥{{ money(pay.row.amount) }}</b>
          </div>
        </div>
        <dl class="kv-list brief-kv">
          <dt>收款户名</dt>
          <dd>{{ pay.row.accountName }}</dd>
          <dt>开户行</dt>
          <dd>{{ pay.row.bankName }}</dd>
          <dt>收款账号</dt>
          <dd class="mono">{{ pay.row.accountNo }}</dd>
        </dl>
        <div class="field" style="margin-top: 12px">
          <label for="wd-pay-voucher">打款凭证号 <em>*</em></label>
          <input
            id="wd-pay-voucher"
            v-model="pay.voucherNo"
            class="input"
            maxlength="100"
            placeholder="例如：BANK-20261215-002"
            @keyup.enter="submitPay"
          />
        </div>
        <div class="field" style="margin-top: 12px">
          <label for="wd-pay-remark">打款备注 <span class="muted">（选填，≤200 字）</span></label>
          <textarea
            id="wd-pay-remark"
            v-model="pay.remark"
            class="textarea"
            maxlength="200"
            style="min-height: 64px"
            placeholder="付款账户、流水摘要等"
          />
        </div>
        <div class="dialog-note">
          <AppIcon name="alert-triangle" :size="13" />
          演示环境为人工确认打款，不接真实银行 / 微信付款；确认后扣减冻结金额、累计已提现、写资金流水并通知商家，不可撤回。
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
    <el-drawer v-model="drawer.open" size="520px" :title="drawer.detail?.applyNo || '提现详情'">
      <div v-loading="drawer.loading" style="min-height: 200px">
        <template v-if="drawer.detail">
          <div class="drawer-block">
            <div class="drawer-label"><AppIcon name="bank" :size="13" />提现信息</div>
            <dl class="kv-list" style="grid-template-columns: 86px minmax(0, 1fr)">
              <dt>状态</dt>
              <dd>
                <span class="pill" :class="STATUS_PILL[drawer.detail.status] || 'gray'">
                  {{ STATUS_LABEL[drawer.detail.status] || drawer.detail.status }}
                </span>
              </dd>
              <dt>申请单号</dt>
              <dd class="mono">{{ drawer.detail.applyNo }}</dd>
              <dt>商家</dt>
              <dd>{{ drawer.detail.merchantName || `商家 #${drawer.detail.merchantId}` }} <span class="mono muted">#{{ drawer.detail.merchantId }}</span></dd>
              <dt>提现金额</dt>
              <dd class="num"><b>¥{{ money(drawer.detail.amount) }}</b></dd>
              <dt>申请时间</dt>
              <dd class="num">{{ formatFull(drawer.detail.createTime) }}</dd>
              <template v-if="drawer.detail.auditTime">
                <dt>审核时间</dt>
                <dd class="num">{{ formatFull(drawer.detail.auditTime) }}</dd>
              </template>
              <template v-if="drawer.detail.rejectReason">
                <dt>驳回原因</dt>
                <dd style="color: var(--danger)">{{ drawer.detail.rejectReason }}</dd>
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
            <div class="drawer-label"><AppIcon name="wallet" :size="13" />收款账户</div>
            <dl class="kv-list" style="grid-template-columns: 86px minmax(0, 1fr)">
              <dt>户名</dt>
              <dd>{{ drawer.detail.accountName }}</dd>
              <dt>开户行</dt>
              <dd>{{ drawer.detail.bankName }}</dd>
              <dt>账号</dt>
              <dd class="mono">{{ drawer.detail.accountNo }}</dd>
            </dl>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.wd-toolbar {
  padding-bottom: 0;
  border-bottom: 0;
}

.wd-toolbar + .filter-bar {
  border-top: 0;
}

.link-btn.is-disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.dialog-body {
  font-size: 12.5px;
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

.brief-kv {
  margin-top: 12px;
  grid-template-columns: 72px minmax(0, 1fr);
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

@media (max-width: 680px) {
  .brief-box {
    flex-direction: column;
    align-items: flex-start;
  }

  .brief-amount {
    text-align: left;
  }
}
</style>
