<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import {
  AFTER_SALE_ACTION_LABEL,
  AFTER_SALE_STATUS_LABEL,
  AFTER_SALE_TYPE_LABEL,
  REFUND_STATUS_LABEL,
  arbitrateAfterSale,
  getAfterSale,
  getSlaConfig,
  listAfterSales,
  retryRefund,
  updateSlaConfig,
  type AfterSaleDetail,
  type AfterSaleListItem,
  type AfterSaleSlaConfig,
} from '@/api/after-sales'
import { useAuthStore } from '@/stores/auth'
import { useOverviewStore } from '@/stores/overview'

const auth = useAuthStore()
const overview = useOverviewStore()
const canConfigSla = computed(() => auth.has('platform:after-sale:sla-config'))
/** SLA 阈值（数据驱动列表底色与兜底等待判定；接口失败时沿用后端默认 24/48） */
const slaConfig = ref<AfterSaleSlaConfig>({ warnHours: 24, overdueHours: 48 })

type Tone = 'warn' | 'success' | 'danger' | 'gray' | 'primary'
const STATUS_PILL: Record<string, Tone> = {
  PENDING_MERCHANT: 'warn',
  WAIT_BUYER_RETURN: 'warn',
  BUYER_RETURNED: 'warn',
  MERCHANT_RECEIVED: 'success',
  REFUNDING: 'primary',
  REFUND_FAILED: 'danger',
  COMPLETED: 'success',
  MERCHANT_REJECTED: 'danger',
  PLATFORM_PENDING: 'warn',
  PLATFORM_REJECTED: 'danger',
  CANCELLED: 'gray',
}

const TABS = [
  { key: '', label: '全部' },
  { key: 'PLATFORM_PENDING', label: '平台介入' },
  { key: 'REFUND_FAILED', label: '退款失败' },
  { key: 'PENDING_MERCHANT', label: '待商家处理' },
  { key: 'COMPLETED', label: '已完成' },
]

const status = ref('')
const keyword = ref('')
const rows = ref<AfterSaleListItem[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 8
const loading = ref(false)
const pendingCount = ref(0)
const failedCount = ref(0)

const selectedNo = ref<string | null>(null)
const detail = ref<AfterSaleDetail | null>(null)
const detailLoading = ref(false)
const selectedCard = ref<AfterSaleListItem | null>(null)

const verdict = ref<'APPROVE' | 'REJECT'>('APPROVE')
const remark = ref('')
const acting = ref(false)

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const pendingTotal = computed(() => pendingCount.value + failedCount.value)

function pillTone(value: string): Tone {
  return STATUS_PILL[value] ?? 'gray'
}

function formatFull(value?: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function shortMoment(value?: string | null) {
  return value ? value.replace('T', ' ').slice(5, 16) : '—'
}

/** 最新状态时间：后端已保证排序；列表主时点取 latestStatusTime（缺省回退 updateTime / createTime） */
function latestOf(row: AfterSaleListItem) {
  return row.latestStatusTime || row.updateTime || row.createTime
}

/**
 * 等待/完成状态文案：
 * - 待商家处理 / 待平台裁决直接渲染后端 SLA（pendingHours + slaLevel，等级阈值来自 sla-config）；
 * - 其他进行中状态（待买家退货、退款中等）后端无 SLA 字段，按 latestStatusTime 本地兜底，
 *   兜底阈值同样取 slaConfig（warnHours / overdueHours），不再硬编码 24/48；
 * - 失败单显示等待重试；终态显示更新时间。
 */
function waitInfo(row: AfterSaleListItem) {
  const time = latestOf(row)
  const { warnHours, overdueHours } = slaConfig.value
  if (row.status === 'REFUND_FAILED') return { text: '无需倒计时 · 等待重试', danger: true, idle: false }
  if (['COMPLETED', 'CANCELLED', 'MERCHANT_REJECTED', 'PLATFORM_REJECTED'].includes(row.status)) {
    return { text: `更新于 ${shortMoment(time)}`, danger: false, idle: true }
  }
  if (typeof row.pendingHours === 'number' && row.pendingHours >= 0) {
    const hours = row.pendingHours
    const text =
      hours < 1
        ? `已等待 ${Math.max(1, Math.round(hours * 60))} 分钟`
        : `已等待 ${hours >= 100 ? Math.round(hours) : hours.toFixed(1)} 小时`
    const overdue = row.slaLevel === 'OVERDUE' || hours >= overdueHours
    return {
      text: overdue ? `${text} · 超时` : text,
      danger: overdue || row.slaLevel === 'WARN' || hours >= warnHours,
      idle: false,
    }
  }
  const ms = Date.now() - new Date(time).getTime()
  if (Number.isNaN(ms)) return { text: '—', danger: false, idle: true }
  const minutes = Math.max(1, Math.floor(ms / 60000))
  if (minutes < 60) return { text: `已等待 ${minutes} 分钟`, danger: minutes / 60 >= warnHours, idle: false }
  const hours = minutes / 60
  const overdue = hours >= overdueHours
  return {
    text: `已等待 ${hours >= 100 ? Math.round(hours) : hours.toFixed(1)} 小时${overdue ? ' · 超时' : ''}`,
    danger: overdue || hours >= warnHours,
    idle: false,
  }
}

/* ---------- SLA 阈值配置（T-1216-01） ---------- */
const slaDialog = reactive({ open: false, saving: false, warnHours: 24, overdueHours: 48 })

async function loadSlaConfig() {
  try {
    const cfg = await getSlaConfig()
    if (cfg && typeof cfg.warnHours === 'number' && typeof cfg.overdueHours === 'number') {
      slaConfig.value = cfg
    }
  } catch {
    /* 读取失败沿用默认 24/48，不阻塞列表 */
  }
}

function openSlaDialog() {
  if (!canConfigSla.value) return
  slaDialog.warnHours = slaConfig.value.warnHours
  slaDialog.overdueHours = slaConfig.value.overdueHours
  slaDialog.open = true
}

async function saveSlaConfig() {
  if (slaDialog.saving) return
  const warnRaw = Number(slaDialog.warnHours)
  const overdueRaw = Number(slaDialog.overdueHours)
  if (!Number.isInteger(warnRaw) || !Number.isInteger(overdueRaw)) {
    ElMessage.warning('预警阈值与超时阈值必须为整数小时')
    return
  }
  if (warnRaw < 1 || warnRaw > 720) {
    ElMessage.warning('预警阈值需在 1~720 小时之间')
    return
  }
  if (overdueRaw < 2 || overdueRaw > 720) {
    ElMessage.warning('超时阈值需在 2~720 小时之间')
    return
  }
  if (overdueRaw <= warnRaw) {
    ElMessage.warning('超时阈值必须大于预警阈值')
    return
  }
  try {
    await ElMessageBox.confirm(
      `将售后 SLA 阈值调整为：预警 ${warnRaw} 小时、超时 ${overdueRaw} 小时？保存后即时生效（列表 SLA 等级与超时催办同源）。`,
      '保存 SLA 阈值',
      { confirmButtonText: '保存', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  slaDialog.saving = true
  try {
    const updated = await updateSlaConfig({ warnHours: warnRaw, overdueHours: overdueRaw })
    if (updated) slaConfig.value = updated
    ElMessage.success(`SLA 阈值已更新：预警 ${slaConfig.value.warnHours} 小时 / 超时 ${slaConfig.value.overdueHours} 小时`)
    slaDialog.open = false
    await Promise.all([loadCounts(), load()])
  } catch {
    /* 拦截器已提示 */
  } finally {
    slaDialog.saving = false
  }
}

async function refresh() {
  await Promise.all([loadSlaConfig(), loadCounts(), load()])
}

async function loadCounts() {
  const [pending, failed] = await Promise.all([
    listAfterSales({ status: 'PLATFORM_PENDING', pageNum: 1, pageSize: 1 }),
    listAfterSales({ status: 'REFUND_FAILED', pageNum: 1, pageSize: 1 }),
  ])
  pendingCount.value = pending.total ?? 0
  failedCount.value = failed.total ?? 0
}

async function load() {
  loading.value = true
  try {
    const res = await listAfterSales({
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize,
    })
    rows.value = res.list ?? []
    total.value = res.total ?? 0
    const keep = rows.value.find((item) => item.afterSaleNo === selectedNo.value)
    if (keep) {
      selectedCard.value = keep
    } else if (rows.value.length) {
      await selectRow(rows.value[0])
    } else {
      selectedNo.value = null
      selectedCard.value = null
      detail.value = null
    }
  } finally {
    loading.value = false
  }
}

async function selectRow(row: AfterSaleListItem | null) {
  if (!row) return
  selectedNo.value = row.afterSaleNo
  selectedCard.value = row
  verdict.value = 'APPROVE'
  remark.value = ''
  detail.value = null
  detailLoading.value = true
  try {
    detail.value = await getAfterSale(row.afterSaleNo)
  } catch {
    ElMessage.error('售后详情加载失败')
  } finally {
    detailLoading.value = false
  }
}

function pickTab(key: string) {
  status.value = key
  pageNum.value = 1
  selectedNo.value = null
  load()
}

function search() {
  pageNum.value = 1
  load()
}

function goPage(next: number) {
  if (next < 1 || next > totalPages.value) return
  pageNum.value = next
  load()
}

async function submitArbitrate() {
  if (!detail.value) return
  const text = remark.value.trim()
  if (text.length > 500) {
    ElMessage.warning('裁决说明不能超过 500 字')
    return
  }
  const label = verdict.value === 'APPROVE' ? '支持买家并退款' : '驳回买家申请'
  try {
    await ElMessageBox.confirm(`确认「${label}」？裁决结果对买卖双方可见，并写入审核历史。`, '提交裁决', {
      confirmButtonText: '提交',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  acting.value = true
  try {
    await arbitrateAfterSale(detail.value.afterSaleNo, { action: verdict.value, remark: text })
    ElMessage.success('裁决已提交')
    remark.value = ''
    await Promise.all([loadCounts(), load(), overview.load(true)])
    if (selectedNo.value) {
      detail.value = await getAfterSale(selectedNo.value)
    }
  } catch {
    /* 拦截器已提示 */
  } finally {
    acting.value = false
  }
}

async function retry(row: AfterSaleListItem | AfterSaleDetail) {
  acting.value = true
  try {
    await retryRefund(row.afterSaleNo)
    ElMessage.success('已重试退款')
    await Promise.all([loadCounts(), load(), overview.load(true)])
    if (selectedNo.value) detail.value = await getAfterSale(selectedNo.value)
  } catch {
    /* 拦截器已提示 */
  } finally {
    acting.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadSlaConfig(), loadCounts(), load()])
  try {
    await overview.load()
  } catch {
    /* 角标失败不阻塞 */
  }
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">售后监管</h1>
        <p class="page-desc">
          仲裁队列 {{ pendingCount }} 起待裁决、{{ failedCount }} 笔退款待重试；售后等待超过
          {{ slaConfig.warnHours }} 小时进入预警，超过 {{ slaConfig.overdueHours }} 小时标记超时并升级治理。
        </p>
      </div>
      <div class="page-head-actions">
        <span class="tab is-active" style="cursor: default; height: 26px">待处理 {{ pendingTotal }}</span>
        <button
          class="btn btn-outline btn-sm"
          :class="{ 'is-disabled': !canConfigSla }"
          :aria-disabled="!canConfigSla"
          :data-tip="canConfigSla ? undefined : '当前角色无 platform:after-sale:sla-config 权限'"
          type="button"
          @click="openSlaDialog"
        >
          <AppIcon name="settings" :size="14" />SLA 阈值
        </button>
        <button class="btn btn-outline btn-sm" type="button" :disabled="loading" @click="refresh">
          <AppIcon name="trending-up" :size="14" />刷新
        </button>
      </div>
    </div>

    <div class="toolbar" style="margin-bottom: 12px">
      <div class="tabs" role="tablist" aria-label="售后状态">
        <button
          v-for="item in TABS"
          :key="item.key"
          class="tab"
          :class="{ 'is-active': status === item.key }"
          type="button"
          role="tab"
          :aria-selected="status === item.key"
          @click="pickTab(item.key)"
        >
          {{ item.label }}
        </button>
      </div>
      <div class="toolbar-end">
        <label class="search-field" style="width: 230px">
          <AppIcon name="search" :size="14" />
          <input v-model="keyword" type="search" placeholder="售后单号 / 订单号" aria-label="搜索售后单" @keyup.enter="search" />
        </label>
      </div>
    </div>

    <div class="as-layout">
      <section aria-label="仲裁队列">
        <div v-if="rows.length" class="as-list">
          <article
            v-for="row in rows"
            :key="row.afterSaleNo"
            class="as-card"
            :class="{ 'is-active': row.afterSaleNo === selectedNo }"
            style="cursor: pointer"
            @click="selectRow(row)"
          >
            <div class="as-head">
              <span class="as-no">{{ row.afterSaleNo }}</span>
              <span class="tag" :class="row.type === 'RETURN_REFUND' ? 'gold' : 'primary'">
                {{ AFTER_SALE_TYPE_LABEL[row.type] || row.type }}
              </span>
              <span class="pill" :class="pillTone(row.status)">{{ AFTER_SALE_STATUS_LABEL[row.status] || row.status }}</span>
              <span class="spacer" />
              <time class="num">受理 {{ shortMoment(latestOf(row)) }}</time>
            </div>
            <div class="as-reason">{{ row.reason || '未填写原因' }}</div>
            <div class="as-prod">
              <img class="thumb" :src="row.items?.[0]?.productImage || '/logo.svg'" alt="" />
              <div class="as-prod-main">
                <b>{{ row.items?.[0]?.productName || '售后商品' }}</b>
                <span>
                  {{ row.items?.[0]?.skuSpec || '—' }} · 订单 {{ row.orderNo }}
                </span>
              </div>
              <div class="as-amount">
                争议金额
                <b class="num">¥{{ Number(row.refundAmount).toFixed(2) }}</b>
              </div>
            </div>
            <div class="as-foot">
              <span class="tag">{{ row.itemCount ?? row.items?.length ?? 1 }} 件</span>
              <span class="tag">申请于 {{ shortMoment(row.createTime) }}</span>
              <span class="spacer" />
              <span class="countdown" :class="waitInfo(row).danger ? 'is-danger' : waitInfo(row).idle ? 'is-idle' : ''">
                <AppIcon name="timer" :size="12" />{{ waitInfo(row).text }}
              </span>
              <button class="btn btn-outline btn-sm" type="button" @click.stop="selectRow(row)">查看详情</button>
              <button
                v-if="row.status === 'PLATFORM_PENDING'"
                class="btn btn-primary btn-sm"
                type="button"
                @click.stop="selectRow(row)"
              >
                立即裁决
              </button>
              <button
                v-else-if="row.status === 'REFUND_FAILED'"
                class="btn btn-primary btn-sm"
                type="button"
                :disabled="acting"
                @click.stop="retry(row)"
              >
                重试退款
              </button>
            </div>
          </article>
        </div>
        <div v-else class="card">
          <div class="empty">
            <AppIcon name="inbox" :size="32" />
            <b>{{ loading ? '加载中…' : '暂无售后单' }}</b>
            <p>切换上方状态标签或清空搜索条件再试。</p>
          </div>
        </div>

        <div class="card-foot" style="margin-top: 12px; border: 1px solid var(--border); border-radius: var(--radius-card); background: var(--surface)">
          <span class="pager-total">共 {{ total }} 条 · 第 {{ pageNum }} / {{ totalPages }} 页</span>
          <div class="pager">
            <button class="page-btn" type="button" :disabled="pageNum <= 1" aria-label="上一页" @click="goPage(pageNum - 1)">上一页</button>
            <button class="page-btn" type="button" :disabled="pageNum >= totalPages" aria-label="下一页" @click="goPage(pageNum + 1)">下一页</button>
          </div>
        </div>

        <div class="drawer-hint" style="margin-top: 12px">
          <AppIcon name="scale" :size="12" />
          裁决口径：商品描述与实物不一致、且商家无法提供同批次质检报告时，优先支持买家。
        </div>
      </section>

      <aside class="as-panel" aria-label="仲裁详情">
        <div v-loading="detailLoading" class="card">
          <template v-if="detail">
            <div class="panel-head">
              <div>
                <div class="panel-no">{{ detail.afterSaleNo }}</div>
                <div class="panel-sub">订单 {{ detail.orderNo }} · {{ detail.storeName }}</div>
              </div>
              <span class="pill" :class="pillTone(detail.status)">
                {{ AFTER_SALE_STATUS_LABEL[detail.status] || detail.status }}
              </span>
            </div>
            <div class="panel-body">
              <div class="panel-block">
                <div class="panel-label">争议概要</div>
                <div class="panel-quote">{{ detail.reason || '未填写原因' }}</div>
                <div style="margin-top: 8px">
                  <div class="panel-kv"><span>售后类型</span><b>{{ AFTER_SALE_TYPE_LABEL[detail.type] || detail.type }}</b></div>
                  <div class="panel-kv"><span>申请时间</span><b class="num">{{ formatFull(detail.createTime) }}</b></div>
                  <div class="panel-kv"><span>商家处理时间</span><b class="num">{{ formatFull(detail.merchantAuditTime) }}</b></div>
                  <div class="panel-kv"><span>平台裁决时间</span><b class="num">{{ formatFull(detail.platformAuditTime) }}</b></div>
                  <div v-if="detail.status === 'PLATFORM_PENDING'" class="panel-kv">
                    <span>申请介入时间</span><b class="num">{{ formatFull(detail.latestStatusTime) }}</b>
                  </div>
                  <div v-if="detail.returnTime || detail.completeTime" class="panel-kv">
                    <span>{{ detail.completeTime ? '完成时间' : '寄回时间' }}</span>
                    <b class="num">{{ formatFull(detail.completeTime || detail.returnTime) }}</b>
                  </div>
                  <div class="panel-kv total">
                    <span>争议金额</span><b class="num">¥{{ Number(detail.refundAmount).toFixed(2) }}</b>
                  </div>
                </div>
              </div>

              <div class="panel-block">
                <div class="panel-label">双方陈述</div>
                <div class="panel-quote" style="border-left-color: var(--primary)">
                  <b style="font-size: 10px; color: var(--muted)">买家</b><br />{{ detail.description || '买家未填写补充说明' }}
                </div>
                <div class="panel-quote" style="border-left-color: var(--gold); margin-top: 6px">
                  <b style="font-size: 10px; color: var(--muted)">商家</b><br />{{ detail.merchantRemark || '商家未填写处理说明' }}
                </div>
              </div>

              <div class="panel-block">
                <div class="panel-label">证据材料 · {{ detail.images?.length ?? 0 }} 张</div>
                <div v-if="detail.images?.length" class="evidence-grid">
                  <div v-for="(image, index) in detail.images" :key="index" class="evidence" :title="`证据 ${index + 1}`">
                    <img :src="image" alt="" style="width: 100%; height: 100%; object-fit: cover; border-radius: 7px" />
                  </div>
                </div>
                <div v-else class="panel-note" style="background: var(--surface-warm); color: var(--sub); border: 1px solid var(--border)">
                  <AppIcon name="info" :size="12" /> 买家未上传图片证据，以文字陈述与订单记录为准。
                </div>
              </div>

              <div class="panel-block">
                <div class="panel-label">售后商品 · {{ detail.itemCount ?? detail.items?.length ?? 0 }} 件</div>
                <div v-for="item in detail.items" :key="item.orderItemId" class="panel-kv" style="align-items: flex-start">
                  <span style="max-width: 58%">
                    <img
                      class="thumb"
                      :src="item.productImage || '/logo.svg'"
                      alt=""
                      style="width: 28px; height: 28px; vertical-align: middle; margin-right: 6px"
                    />
                    {{ item.productName }}<br />
                    <small class="muted">{{ item.skuSpec || '—' }} × {{ item.quantity }}</small>
                  </span>
                  <b class="num">¥{{ Number(item.refundAmount).toFixed(2) }}</b>
                </div>
              </div>

              <div class="panel-block">
                <div class="panel-label">调解记录</div>
                <div v-if="detail.logs?.length" class="panel-timeline">
                  <div v-for="(log, index) in detail.logs" :key="index" class="tl-item">
                    <b>{{ AFTER_SALE_ACTION_LABEL[log.action] || log.action }}</b>
                    <span>{{ log.remark || '—' }}</span>
                    <time class="num">{{ shortMoment(log.createTime) }}</time>
                  </div>
                </div>
                <div v-else class="muted" style="font-size: 11px">暂无处理记录</div>
              </div>

              <div v-if="detail.refund" class="panel-block">
                <div class="panel-label">退款记录</div>
                <div class="panel-kv"><span>退款单号</span><b class="mono">{{ detail.refund.refundNo }}</b></div>
                <div class="panel-kv">
                  <span>渠道 / 状态</span>
                  <b>{{ detail.refund.channel }} · {{ REFUND_STATUS_LABEL[detail.refund.status] || detail.refund.status }}</b>
                </div>
                <div v-if="detail.refund.errorMsg" class="panel-kv">
                  <span>失败原因</span><b style="color: var(--danger)">{{ detail.refund.errorMsg }}</b>
                </div>
              </div>

              <div v-if="detail.status === 'PLATFORM_PENDING'" class="panel-block">
                <div class="panel-label">裁决</div>
                <div class="radio-row" style="margin-top: 6px">
                  <label class="radio-card" :class="{ 'is-active': verdict === 'APPROVE' }">
                    <input v-model="verdict" type="radio" value="APPROVE" /> 支持买家 · 全额退款
                  </label>
                  <label class="radio-card" :class="{ 'is-active': verdict === 'REJECT' }">
                    <input v-model="verdict" type="radio" value="REJECT" /> 驳回买家申请
                  </label>
                </div>
                <div class="field" style="margin-top: 10px">
                  <label for="verdict-note">裁决说明 <span class="muted">（对双方可见，≤500 字）</span></label>
                  <textarea
                    id="verdict-note"
                    v-model="remark"
                    class="textarea"
                    maxlength="500"
                    style="min-height: 64px"
                    placeholder="写明依据的规则条款与证据编号"
                  />
                </div>
                <div class="panel-actions">
                  <button class="btn btn-primary btn-block" type="button" :disabled="acting" @click="submitArbitrate">
                    <AppIcon name="gavel" :size="14" />提交裁决
                  </button>
                </div>
                <div class="panel-note">
                  <AppIcon name="alert-triangle" :size="12" /> 支持买家后将按原支付渠道全额退款，提交后不可撤回。
                </div>
              </div>

              <div v-else class="panel-block">
                <div class="panel-label">处理结果</div>
                <div
                  class="panel-note"
                  style="background: var(--surface-warm); color: var(--sub); border: 1px solid var(--border)"
                >
                  <AppIcon name="info" :size="12" />
                  {{
                    detail.status === 'REFUND_FAILED'
                      ? '退款调用失败，可直接重试退款；无需再次裁决。'
                      : '本案当前无需平台裁决，处理进度见上方调解记录。'
                  }}
                </div>
                <div v-if="detail.status === 'REFUND_FAILED'" class="panel-actions">
                  <button class="btn btn-primary btn-block" type="button" :disabled="acting" @click="retry(detail)">
                    重试退款
                  </button>
                </div>
              </div>
            </div>
          </template>
          <div v-else class="empty">
            <AppIcon name="scale" :size="32" />
            <b>选择左侧售后单</b>
            <p>查看争议概要、双方陈述、证据与调解记录。</p>
          </div>
        </div>
      </aside>
    </div>

    <!-- SLA 阈值配置（T-1216-01） -->
    <el-dialog v-model="slaDialog.open" title="售后 SLA 阈值配置" width="480px" :close-on-click-modal="false">
      <div class="dialog-body">
        <div class="brief-box">
          <div>
            <span class="strong">当前生效阈值</span>
            <span class="sub">预警 {{ slaConfig.warnHours }} 小时 · 超时 {{ slaConfig.overdueHours }} 小时</span>
          </div>
          <div class="brief-amount">
            <span>最近更新</span>
            <b class="num" style="font-size: 12px">{{ slaConfig.updateTime ? formatFull(slaConfig.updateTime) : '默认配置' }}</b>
          </div>
        </div>
        <div class="form-grid" style="margin-top: 14px">
          <div class="field">
            <label for="sla-warn-hours">预警阈值 <em>*</em> <span class="muted">（小时）</span></label>
            <input
              id="sla-warn-hours"
              v-model.number="slaDialog.warnHours"
              class="input"
              type="number"
              min="1"
              max="720"
              step="1"
              placeholder="1 ~ 720"
            />
          </div>
          <div class="field">
            <label for="sla-overdue-hours">超时阈值 <em>*</em> <span class="muted">（小时）</span></label>
            <input
              id="sla-overdue-hours"
              v-model.number="slaDialog.overdueHours"
              class="input"
              type="number"
              min="2"
              max="720"
              step="1"
              placeholder="2 ~ 720"
            />
          </div>
        </div>
        <div class="dialog-note">
          <AppIcon name="alert-triangle" :size="13" />
          取值范围 1~720 整数小时，超时阈值必须大于预警阈值；保存后立即生效：列表 SLA 等级（预警 / 超时）与超时催办通知同源更新，7 天未处理自动同意规则不受影响。
        </div>
        <div class="dialog-actions">
          <button class="btn btn-outline" type="button" @click="slaDialog.open = false">取消</button>
          <button class="btn btn-primary" type="button" :disabled="slaDialog.saving" @click="saveSlaConfig">
            {{ slaDialog.saving ? '保存中…' : '保存阈值' }}
          </button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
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

.brief-box .strong {
  display: block;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink);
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
