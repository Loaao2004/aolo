<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { approveMerchant, getMerchant, listMerchants, rejectMerchant } from '@/api/merchant'
import type { MerchantApply } from '@/api/types'
import { useOverviewStore } from '@/stores/overview'

const overview = useOverviewStore()

type TabKey = 'PENDING' | 'APPROVED' | 'REJECTED' | 'FROZEN'
const TABS: { key: TabKey; label: string }[] = [
  { key: 'PENDING', label: '待审核' },
  { key: 'APPROVED', label: '已通过' },
  { key: 'REJECTED', label: '已驳回' },
  { key: 'FROZEN', label: '已冻结' },
]
const TONE: Record<string, string> = { PENDING: 'warn', APPROVED: 'success', REJECTED: 'danger', FROZEN: 'gray' }
const LABEL: Record<string, string> = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回', FROZEN: '已冻结' }

/** 驳回短语料：点一下填入文本框，商家收到的就是这句 */
const REJECT_PRESETS = [
  '营业执照名称与申请主体名称不一致，请重新上传最新执照',
  '食品经营许可证缺失第 2 页（经营范围页），请补齐后重提',
  '许可证经营范围不包含所申请类目，请补充对应资质',
  '缺少品牌授权书，授权链路不完整',
  '资质证件已过有效期，请更换为有效期内的证件',
]

const tab = ref<TabKey>('PENDING')
const counts = ref<Record<TabKey, number>>({ PENDING: 0, APPROVED: 0, REJECTED: 0, FROZEN: 0 })
const rows = ref<MerchantApply[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 10
const keyword = ref('')
const loading = ref(false)

const selectedId = ref<number | null>(null)
const detail = ref<MerchantApply | null>(null)
const detailLoading = ref(false)
const rejectReason = ref('')
const acting = ref(false)

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const totalApply = computed(() => counts.value.PENDING + counts.value.APPROVED + counts.value.REJECTED + counts.value.FROZEN)
const isPending = computed(() => detail.value?.status === 'PENDING')
const approvedCount = computed(() => overview.dashboard?.merchantApproved ?? 0)

async function loadCounts() {
  const entries = await Promise.all(
    TABS.map(async (item) => {
      const res = await listMerchants({ status: item.key, pageNum: 1, pageSize: 1 })
      return [item.key, res.total ?? 0] as const
    }),
  )
  counts.value = Object.fromEntries(entries) as Record<TabKey, number>
}

async function load() {
  loading.value = true
  try {
    const res = await listMerchants({
      status: tab.value,
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize,
    })
    rows.value = res.list ?? []
    total.value = res.total ?? 0
    if (!rows.value.some((item) => item.id === selectedId.value)) {
      await pick(rows.value[0] ?? null)
    }
  } finally {
    loading.value = false
  }
}

async function pick(row: MerchantApply | null) {
  rejectReason.value = ''
  selectedId.value = row?.id ?? null
  if (!row) {
    detail.value = null
    return
  }
  detail.value = row
  detailLoading.value = true
  try {
    detail.value = await getMerchant(row.id)
  } catch {
    /* 列表数据已够展示，详情失败不阻塞 */
  } finally {
    detailLoading.value = false
  }
}

function switchTab(key: TabKey) {
  tab.value = key
  pageNum.value = 1
  selectedId.value = null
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

function shortDate(value?: string | null) {
  return value ? value.slice(0, 10) : '—'
}

function shortTime(value?: string | null) {
  return value ? value.slice(11, 16) : ''
}

function formatFull(value?: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

async function approve() {
  if (!detail.value) return
  try {
    await ElMessageBox.confirm(
      `通过「${detail.value.merchantName}」的入驻申请？通过后将自动开通店铺与商家主账号。`,
      '通过入驻',
      { confirmButtonText: '通过', cancelButtonText: '取消', type: 'info' },
    )
  } catch {
    return
  }
  acting.value = true
  try {
    await approveMerchant(detail.value.id, '资质齐全，审核通过')
    ElMessage.success('已通过入驻申请')
    await Promise.all([loadCounts(), load(), overview.load(true)])
  } catch {
    /* 拦截器已提示 */
  } finally {
    acting.value = false
  }
}

async function reject() {
  if (!detail.value) return
  const remark = rejectReason.value.trim()
  if (remark.length < 10) {
    ElMessage.warning('驳回原因至少 10 个字，且需写明缺什么、怎么补')
    return
  }
  try {
    await ElMessageBox.confirm(`驳回「${detail.value.merchantName}」并发送原因给商家？驳回文案会原样推送到商家中心。`, '驳回申请', {
      confirmButtonText: '驳回',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  acting.value = true
  try {
    await rejectMerchant(detail.value.id, remark)
    ElMessage.success('已驳回并通知商家')
    rejectReason.value = ''
    await Promise.all([loadCounts(), load(), overview.load(true)])
  } catch {
    /* 拦截器已提示 */
  } finally {
    acting.value = false
  }
}

function usePreset(text: string) {
  rejectReason.value = text
}

onMounted(async () => {
  await Promise.all([loadCounts(), load()])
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
        <h1 class="page-title">商家审核</h1>
        <p class="page-desc">
          入驻申请 {{ totalApply }} 份，{{ approvedCount }} 家已营业，{{ counts.PENDING }} 家待审；结论将同步到商家主账号、店铺与站内信。
        </p>
      </div>
      <div class="page-head-actions">
        <span class="tag" :class="counts.PENDING ? 'warn' : ''">待审 {{ counts.PENDING }} 件</span>
      </div>
    </div>

    <div class="review-layout">
      <div class="review-main">
        <section class="card" aria-labelledby="merchant-table-title">
          <div class="card-head">
            <h2 id="merchant-table-title" class="card-title">入驻申请</h2>
            <div class="tabs" role="tablist" aria-label="商家审核状态">
              <button
                v-for="item in TABS"
                :key="item.key"
                class="tab"
                :class="{ 'is-active': tab === item.key }"
                type="button"
                role="tab"
                :aria-selected="tab === item.key"
                @click="switchTab(item.key)"
              >
                {{ item.label }}<em>{{ counts[item.key] }}</em>
              </button>
            </div>
          </div>

          <div class="toolbar">
            <label class="search-field">
              <AppIcon name="search" :size="15" />
              <input v-model="keyword" type="search" placeholder="店铺名称 / 申请编号" aria-label="搜索入驻申请" @keyup.enter="search" />
            </label>
            <div class="toolbar-end">
              <span class="muted" style="font-size: 11px">按提交时间倒序 · 共 {{ total }} 条</span>
            </div>
          </div>

          <div class="table-wrap">
            <table class="data">
              <thead>
                <tr>
                  <th>店铺 / 申请编号</th>
                  <th>资质证号</th>
                  <th>联系人</th>
                  <th>提交时间</th>
                  <th>状态</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody v-if="rows.length">
                <tr
                  v-for="row in rows"
                  :key="row.id"
                  :class="{ 'is-active': row.id === selectedId }"
                  style="cursor: pointer"
                  @click="pick(row)"
                >
                  <td class="no-wrap">
                    <span class="strong">{{ row.merchantName }}</span>
                    <span class="sub mono">{{ row.applyNo }}</span>
                  </td>
                  <td class="no-wrap">
                    <span class="mono">{{ row.licenseNo || '—' }}</span>
                    <span class="sub mono">{{ row.username }}</span>
                  </td>
                  <td class="no-wrap">
                    {{ row.contactName || '—' }}
                    <span class="sub num">{{ row.contactPhone || '—' }}</span>
                  </td>
                  <td class="time-cell num">
                    {{ shortDate(row.createTime) }}
                    <span class="sub num">{{ shortTime(row.createTime) }}</span>
                  </td>
                  <td>
                    <span class="pill" :class="TONE[row.status] || 'gray'">{{ LABEL[row.status] || row.status }}</span>
                  </td>
                  <td>
                    <div class="row-actions">
                      <button class="link-btn" type="button" @click.stop="pick(row)">
                        {{ row.status === 'PENDING' ? '审核' : '查看' }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
            <div v-if="!rows.length" class="empty">
              <AppIcon name="inbox" :size="32" />
              <b>{{ loading ? '加载中…' : '暂无记录' }}</b>
              <p>切换上方的状态标签查看其他审核记录。</p>
            </div>
          </div>

          <div class="card-foot">
            <span class="pager-total">共 {{ total }} 条</span>
            <div class="pager">
              <button class="page-btn" type="button" :disabled="pageNum <= 1" aria-label="上一页" @click="goPage(pageNum - 1)">上一页</button>
              <button class="page-btn is-active" type="button" aria-current="page">{{ pageNum }} / {{ totalPages }}</button>
              <button class="page-btn" type="button" :disabled="pageNum >= totalPages" aria-label="下一页" @click="goPage(pageNum + 1)">下一页</button>
            </div>
            <span class="muted" style="margin-left: auto">全平台在营 {{ approvedCount }} 家 · 冻结 {{ overview.dashboard?.merchantDisabled ?? 0 }} 家</span>
          </div>
        </section>

        <section class="card" aria-labelledby="rule-title">
          <div class="card-head">
            <h2 id="rule-title" class="card-title">审核口径 <span>平台治理规范 v2.4</span></h2>
          </div>
          <div class="card-body" style="padding: 14px 18px">
            <div class="rule-list">
              <div class="rule-item">
                <AppIcon name="check-circle" :size="14" />
                <span><b>证照一致性</b>：申请主体名称须与营业执照、许可证完全一致，且许可证经营范围覆盖所申请品类。</span>
              </div>
              <div class="rule-item">
                <AppIcon name="check-circle" :size="14" />
                <span><b>一类一证</b>：同一主体最多开设 1 家店铺，重复申请需先注销原店铺。</span>
              </div>
              <div class="rule-item">
                <AppIcon name="alert-triangle" :size="14" />
                <span><b>驳回必写原因</b>：缺页、超经营范围、授权链路不完整，需写明补正材料与重提入口（不少于 10 字）。</span>
              </div>
            </div>
          </div>
        </section>
      </div>

      <aside class="review-drawer" aria-label="审核抽屉">
        <div v-loading="detailLoading" class="card">
          <template v-if="detail">
            <div class="drawer-head">
              <div>
                <div class="drawer-no">{{ detail.applyNo }}</div>
                <h2>{{ detail.merchantName }}</h2>
                <div style="margin-top: 5px">
                  <span class="pill" :class="TONE[detail.status] || 'gray'">{{ LABEL[detail.status] || detail.status }}</span>
                  <span class="tag" style="margin-left: 5px">资质证号 {{ detail.licenseNo || '未填写' }}</span>
                </div>
              </div>
            </div>
            <div class="drawer-body">
              <div class="drawer-block">
                <div class="drawer-label"><AppIcon name="image" :size="13" />资质材料</div>
                <div class="doc-grid">
                  <div v-if="detail.licenseImage" class="doc-thumb" style="cursor: default">
                    <img :src="detail.licenseImage" alt="营业执照" style="width: 100%; height: 100%; object-fit: contain" />
                    <span>营业执照</span>
                  </div>
                  <div v-else class="doc-thumb is-missing">
                    <AppIcon name="alert-triangle" :size="14" />
                    <span>营业执照</span>
                    <em>未上传</em>
                  </div>
                </div>
                <div v-if="!detail.licenseImage" class="doc-note">
                  <AppIcon name="alert-triangle" :size="12" /><span>商家未上传资质图片，驳回前请先与联系人核实。</span>
                </div>
              </div>

              <div class="drawer-block">
                <div class="drawer-label"><AppIcon name="building" :size="13" />主体信息</div>
                <dl class="kv-list">
                  <dt>主体名称</dt><dd>{{ detail.merchantName }}</dd>
                  <dt>资质证号</dt><dd class="mono">{{ detail.licenseNo || '—' }}</dd>
                  <dt>联系人</dt><dd>{{ detail.contactName || '—' }} · {{ detail.contactPhone || '—' }}</dd>
                  <dt>登录账号</dt><dd class="mono">{{ detail.username || '—' }}</dd>
                  <dt>申请时间</dt><dd class="num">{{ formatFull(detail.createTime) }}</dd>
                  <dt>最近更新</dt><dd class="num">{{ formatFull(detail.updateTime) }}</dd>
                </dl>
              </div>

              <div v-if="isPending" class="drawer-block">
                <div class="drawer-label"><AppIcon name="gavel" :size="13" />审核结论</div>
                <div class="field">
                  <label for="reject-reason">驳回原因 <span class="muted">（通过时可不填）</span></label>
                  <textarea
                    id="reject-reason"
                    v-model="rejectReason"
                    class="textarea"
                    maxlength="200"
                    placeholder="请写明具体缺失材料或不合规项，商家将收到同一文案"
                  />
                  <span class="hint">驳回文案会原样推送到商家中心，请写清「缺什么、怎么补」；至少 10 个字。</span>
                </div>
                <div class="chips" style="margin-top: 8px">
                  <button
                    v-for="reason in REJECT_PRESETS"
                    :key="reason"
                    class="chip"
                    :class="{ 'is-on': rejectReason === reason }"
                    type="button"
                    @click="usePreset(reason)"
                  >
                    {{ reason }}
                  </button>
                </div>
                <div class="drawer-actions">
                  <button class="btn btn-outline danger" type="button" :disabled="acting" @click="reject">
                    <AppIcon name="x-circle" :size="14" />驳回申请
                  </button>
                  <button class="btn btn-primary" type="button" :disabled="acting" @click="approve">
                    <AppIcon name="check" :size="14" />通过入驻
                  </button>
                </div>
                <div class="drawer-hint">
                  <AppIcon name="info" :size="12" />
                  通过后自动创建店铺与商家主账号，并把商家端权限默认授予该账号。
                </div>
              </div>

              <div v-else class="drawer-block">
                <div class="drawer-label"><AppIcon name="check-circle" :size="13" />审核记录</div>
                <dl class="kv-list" style="grid-template-columns: 70px minmax(0, 1fr)">
                  <dt>审核结论</dt>
                  <dd><span class="pill" :class="TONE[detail.status] || 'gray'">{{ LABEL[detail.status] || detail.status }}</span></dd>
                  <dt>审核时间</dt><dd class="num">{{ formatFull(detail.auditTime) }}</dd>
                  <dt>审核备注</dt><dd>{{ detail.auditRemark || '—' }}</dd>
                </dl>
                <div class="drawer-hint">
                  <AppIcon name="info" :size="12" />
                  如需变更结论，请走「复核」流程并记录审计日志。
                </div>
              </div>
            </div>
          </template>
          <div v-else class="empty">
            <AppIcon name="inbox" :size="32" />
            <b>没有待处理申请</b>
            <p>切换上方的状态标签查看历史审核记录。</p>
          </div>
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.doc-thumb img {
  border-radius: 6px;
}
</style>
