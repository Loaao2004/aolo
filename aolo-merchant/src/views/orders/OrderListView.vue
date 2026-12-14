<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getMerchantOrder, listMerchantOrders, shipMerchantOrder } from '@/api/orders'
import { AFTER_SALE_TYPE_LABEL } from '@/api/after-sales'
import type { MerchantOrder } from '@/api/order-types'
import MIcon from '@/components/MIcon.vue'


const rows = ref<MerchantOrder[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 10
const route = useRoute()
const router = useRouter()
const keyword = ref('')
const status = ref('')
const loading = ref(false)
const counts = reactive<Record<string, number>>({ '': 0, UNPAID: 0, TO_SHIP: 0, SHIPPED: 0, COMPLETED: 0, CANCELLED: 0 })

const tabs = [
  { value: '', label: '全部' },
  { value: 'UNPAID', label: '待付款' },
  { value: 'TO_SHIP', label: '待发货' },
  { value: 'SHIPPED', label: '已发货' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'CANCELLED', label: '已取消' },
]

const statusLabel: Record<string, string> = {
  UNPAID: '待支付', PAID: '已支付', TO_SHIP: '待发货', SHIPPED: '已发货',
  COMPLETED: '已完成', CANCELLED: '已取消', CLOSED: '已关闭', REFUNDED: '已退款',
}
const statusTone: Record<string, string> = {
  UNPAID: 'gray', PAID: 'success', TO_SHIP: 'warn', SHIPPED: 'primary',
  COMPLETED: 'success', CANCELLED: 'gray', CLOSED: 'gray', REFUNDED: 'gray',
}

const selected = ref<Set<string>>(new Set())
const selectable = computed(() => rows.value.filter((o) => o.status === 'TO_SHIP'))
const allChecked = computed(() => selectable.value.length > 0 && selectable.value.every((o) => selected.value.has(o.subOrderNo)))
const blockedOrder = computed(() => rows.value.find((o) => o.shippingBlocked))

const pageCount = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const pageNumbers = computed(() => {
  const out: number[] = []
  const start = Math.max(1, Math.min(pageNum.value - 2, pageCount.value - 4))
  for (let i = start; i <= Math.min(pageCount.value, start + 4); i++) out.push(i)
  return out
})

const detail = reactive<{ visible: boolean; loading: boolean; data: MerchantOrder | null }>({ visible: false, loading: false, data: null })

const shipDialog = reactive<{
  visible: boolean
  submitting: boolean
  orders: MerchantOrder[]
  company: string
  numbers: Record<string, string>
}>({ visible: false, submitting: false, orders: [], company: '顺丰速运', numbers: {} })

const companies = ['顺丰速运', '中通快递', '圆通速递', '韵达快递', '京东物流', '邮政 EMS', '其他']

async function loadCounts() {
  const res = await Promise.all(
    ['', 'UNPAID', 'TO_SHIP', 'SHIPPED', 'COMPLETED', 'CANCELLED'].map(async (s) => {
      const r = await listMerchantOrders({ status: s || undefined, pageNum: 1, pageSize: 1 })
      return [s, r.total || 0] as const
    }),
  )
  res.forEach(([s, n]) => { counts[s] = n })
}

async function load() {
  loading.value = true
  try {
    const res = await listMerchantOrders({
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize,
    })
    rows.value = res.list || []
    total.value = res.total || 0
    const valid = new Set(rows.value.filter((o) => o.status === 'TO_SHIP').map((o) => o.subOrderNo))
    selected.value = new Set([...selected.value].filter((no) => valid.has(no)))
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  const k = String(route.query.keyword || '')
  if (k) keyword.value = k
  await Promise.all([loadCounts(), load()])
})

function pick(value: string) {
  status.value = value
  pageNum.value = 1
  selected.value = new Set()
  load()
}

function openAfterSale(o: MerchantOrder) {
  if (o.afterSaleNo) router.push({ path: '/after-sales', query: { afterSaleNo: o.afterSaleNo } })
}

function search() {
  pageNum.value = 1
  load()
}

function goPage(n: number) {
  if (n < 1 || n > pageCount.value) return
  pageNum.value = n
  load()
}

function toggleAll(e: Event) {
  const on = (e.target as HTMLInputElement).checked
  selected.value = on ? new Set(selectable.value.map((o) => o.subOrderNo)) : new Set()
}

function toggleRow(no: string) {
  const next = new Set(selected.value)
  next.has(no) ? next.delete(no) : next.add(no)
  selected.value = next
}

function firstItem(o: MerchantOrder) {
  return o.items?.[0]
}

async function openDetail(row: MerchantOrder) {
  detail.visible = true
  detail.loading = true
  detail.data = row
  try {
    detail.data = await getMerchantOrder(row.subOrderNo)
  } finally {
    detail.loading = false
  }
}

function openShip(rowsToShip: MerchantOrder[]) {
  const eligible = rowsToShip.filter((o) => o.status === 'TO_SHIP' && !o.shippingBlocked)
  if (!eligible.length) {
    ElMessage.warning('没有可发货的订单')
    return
  }
  shipDialog.orders = eligible
  shipDialog.company = eligible[0].logisticsCompany || '顺丰速运'
  shipDialog.numbers = Object.fromEntries(eligible.map((o) => [o.subOrderNo, '']))
  shipDialog.visible = true
}

function openBatchShip() {
  openShip(rows.value.filter((o) => selected.value.has(o.subOrderNo)))
}

async function submitShip() {
  const empty = shipDialog.orders.find((o) => !shipDialog.numbers[o.subOrderNo]?.trim())
  if (empty) {
    ElMessage.warning(`请填写 ${empty.subOrderNo} 的物流单号`)
    return
  }
  shipDialog.submitting = true
  let ok = 0
  try {
    for (const o of shipDialog.orders) {
      try {
        await shipMerchantOrder(o.subOrderNo, { logisticsCompany: shipDialog.company, logisticsNo: shipDialog.numbers[o.subOrderNo].trim() })
        ok++
      } catch { /* 409 等由拦截器提示，继续处理其它单 */ }
    }
    if (ok) ElMessage.success(`已发货 ${ok} 单`)
    shipDialog.visible = false
    detail.visible = false
    selected.value = new Set()
    await Promise.all([loadCounts(), load()])
  } finally {
    shipDialog.submitting = false
  }
}

function exportCsv() {
  const header = ['子订单号', '主订单号', '买家', '实付', '状态', '下单时间']
  const lines = rows.value.map((o) => [o.subOrderNo, o.mainOrderNo, o.receiverName, String(o.payAmount), statusLabel[o.status] || o.status, o.createTime])
  const csv = '\uFEFF' + [header, ...lines].map((r) => r.map((c) => `"${String(c ?? '').replace(/"/g, '""')}"`).join(',')).join('\n')
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
  const a = document.createElement('a')
  a.href = url
  a.download = `aolo-orders-${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  URL.revokeObjectURL(url)
}
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">订单管理</h1>
      <p class="page-desc">按子订单履约。存在进行中售后的子订单会被锁定，需先处理售后才能发货。</p>
    </div>
    <div class="page-head-actions">
      <button class="btn btn-outline btn-sm" type="button" @click="exportCsv">
        <MIcon name="download" />导出订单
      </button>
      <button class="btn btn-outline btn-sm is-disabled" type="button" aria-disabled="true" data-tip="打印面单需接入物流云，暂未开放">
        <MIcon name="printer" />批量打印面单
      </button>
    </div>
  </div>

  <section class="card">
    <div v-if="blockedOrder" class="order-tip">
      <MIcon name="alert-circle" />
      子订单 {{ blockedOrder.subOrderNo }} 存在进行中的售后（{{ blockedOrder.afterSaleNo }} · {{ AFTER_SALE_TYPE_LABEL[blockedOrder.afterSaleType || ''] || '售后' }}），发货入口已锁定。
    </div>

    <div class="toolbar">
      <div class="tabs" role="tablist" aria-label="订单状态">
        <button
          v-for="t in tabs"
          :key="t.value"
          class="tab"
          :class="{ 'is-active': status === t.value }"
          role="tab"
          :aria-selected="status === t.value"
          type="button"
          @click="pick(t.value)"
        >{{ t.label }} <em>{{ counts[t.value] }}</em></button>
      </div>
      <div class="toolbar-end">
        <label class="search-field">
          <MIcon name="search" />
          <input v-model="keyword" type="search" placeholder="子订单号 / 买家 / 手机号" aria-label="搜索订单" @keyup.enter="search" />
        </label>
        <button class="btn btn-primary" type="button" :class="{ 'is-disabled': !selected.size }" :aria-disabled="!selected.size" @click="openBatchShip">
          <MIcon name="truck" />批量发货{{ selected.size ? `（${selected.size}）` : '' }}
        </button>
      </div>
    </div>

    <div class="table-wrap">
      <table class="data" aria-label="订单列表">
        <thead>
          <tr>
            <th class="cell-check"><input type="checkbox" aria-label="全选" :checked="allChecked" @change="toggleAll" /></th>
            <th>子订单号</th>
            <th>商品</th>
            <th>买家</th>
            <th class="num">实付金额</th>
            <th>状态</th>
            <th>下单时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="o in rows" :key="o.subOrderNo" :class="{ 'is-blocked': o.shippingBlocked }">
            <td class="cell-check">
              <input
                v-if="o.status === 'TO_SHIP'"
                type="checkbox"
                :aria-label="`选择 ${o.subOrderNo}`"
                :checked="selected.has(o.subOrderNo)"
                @change="toggleRow(o.subOrderNo)"
              />
            </td>
            <td>
              <div class="order-cell">
                <span class="order-no">{{ o.subOrderNo }}</span>
                <span class="order-no-sub">主单 {{ o.mainOrderNo }}</span>
                <span v-if="o.shippingBlocked" class="blocked-note">
                  <MIcon name="refresh-ccw" />售后处理中 · {{ o.afterSaleNo }}
                </span>
              </div>
            </td>
            <td>
              <div v-if="firstItem(o)" class="cell-prod">
                <img class="thumb" :src="firstItem(o)!.productImage || ''" :alt="firstItem(o)!.productName" />
                <div>
                  <div class="prod-name">{{ firstItem(o)!.productName }}</div>
                  <div class="prod-spec">{{ firstItem(o)!.skuSpec || '默认规格' }} × {{ firstItem(o)!.quantity }}<span v-if="o.items.length > 1">，等 {{ o.items.length }} 件</span></div>
                </div>
              </div>
            </td>
            <td>
              <div class="buyer-cell">
                <b>{{ o.receiverName }}</b>
                <span>{{ o.logisticsNo ? `${o.logisticsCompany || '物流'} ${o.logisticsNo}` : '收货人 ' + o.receiverName }}</span>
              </div>
            </td>
            <td class="num amount"><span class="cur">¥</span>{{ (o.payAmount ?? 0).toFixed(2) }}</td>
            <td>
              <span class="pill" :class="statusTone[o.status] || 'gray'">{{ statusLabel[o.status] || o.status }}</span>
              <button v-if="o.afterSaleNo && o.status !== 'COMPLETED'" type="button" class="tag primary tag-btn" style="margin-left: 4px" @click.stop="openAfterSale(o)">售后</button>
            </td>
            <td class="time-cell">{{ (o.createTime || '').replace('T', ' ').slice(5, 16) }}</td>
            <td>
              <div class="row-actions">
                <template v-if="o.status === 'TO_SHIP'">
                  <button
                    v-if="o.shippingBlocked"
                    class="btn btn-sm btn-outline is-disabled"
                    type="button"
                    aria-disabled="true"
                    data-tip="存在进行中的售后，不能发货"
                  >发货</button>
                  <button v-else class="btn btn-sm btn-primary" type="button" @click="openShip([o])">发货</button>
                </template>
                <a v-if="o.status === 'SHIPPED'" class="link-btn sep" href="#" @click.prevent="openDetail(o)">物流</a>
                <a class="link-btn" href="#" @click.prevent="openDetail(o)">详情</a>
              </div>
            </td>
          </tr>
          <tr v-if="!rows.length">
            <td colspan="8">
              <div class="empty">
                <MIcon name="truck" />
                <b>没有符合条件的订单</b>
                <p>试试切换状态或清空搜索关键词</p>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="bulkbar">
      <span>已选 <b>{{ selected.size }}</b> 单</span>
      <div class="bulkbar-end">
        <button class="btn btn-outline btn-sm is-disabled" type="button" aria-disabled="true" data-tip="打印面单需接入物流云，暂未开放">
          <MIcon name="printer" />打印面单
        </button>
        <button class="btn btn-primary btn-sm" type="button" :class="{ 'is-disabled': !selected.size }" :aria-disabled="!selected.size" @click="openBatchShip">
          <MIcon name="truck" />批量发货
        </button>
      </div>
    </div>

    <div class="card-foot">
      <span>共 {{ total }} 个子订单 · 当前第 {{ pageNum }} / {{ pageCount }} 页</span>
      <nav class="pager" aria-label="分页">
        <button class="page-btn" type="button" :disabled="pageNum <= 1" aria-label="上一页" @click="goPage(pageNum - 1)">‹</button>
        <button
          v-for="n in pageNumbers"
          :key="n"
          class="page-btn"
          :class="{ 'is-active': n === pageNum }"
          type="button"
          :aria-current="n === pageNum ? 'page' : undefined"
          @click="goPage(n)"
        >{{ n }}</button>
        <button class="page-btn" type="button" :disabled="pageNum >= pageCount" aria-label="下一页" @click="goPage(pageNum + 1)">›</button>
      </nav>
    </div>
  </section>

  <el-dialog v-model="detail.visible" title="订单详情" width="620px">
    <div v-if="detail.data" class="order-detail">
      <div class="od-row"><span>子订单号</span><b>{{ detail.data.subOrderNo }}</b></div>
      <div class="od-row"><span>主订单号</span><b>{{ detail.data.mainOrderNo }}</b></div>
      <div class="od-row"><span>收货人</span><b>{{ detail.data.receiverName }} · {{ detail.data.receiverPhone }}</b></div>
      <div class="od-row"><span>地址</span><b>{{ detail.data.receiverAddress }}</b></div>
      <div class="od-row"><span>实付</span><b>¥{{ (detail.data.payAmount ?? 0).toFixed(2) }}</b></div>
      <div class="od-row"><span>状态</span><span class="pill" :class="statusTone[detail.data.status] || 'gray'">{{ statusLabel[detail.data.status] || detail.data.status }}</span></div>
      <div v-if="detail.data.afterSaleNo" class="od-row">
        <span>售后</span>
        <b>{{ detail.data.afterSaleNo }} · {{ AFTER_SALE_TYPE_LABEL[detail.data.afterSaleType || ''] || '售后' }} · {{ detail.data.afterSaleStatus }}</b>
      </div>
      <div class="od-row"><span>下单时间</span><b>{{ detail.data.createTime }}</b></div>
      <div v-if="detail.data.logisticsNo" class="od-row"><span>物流</span><b>{{ detail.data.logisticsCompany }} {{ detail.data.logisticsNo }}</b></div>

      <div class="od-items">
        <div v-for="it in detail.data.items" :key="it.skuId" class="od-item">
          <img class="thumb" :src="it.productImage || ''" :alt="it.productName" />
          <div>
            <b>{{ it.productName }}</b>
            <span>{{ it.skuSpec || '默认规格' }} × {{ it.quantity }}</span>
          </div>
          <span class="num">¥{{ (it.totalAmount ?? 0).toFixed(2) }}</span>
        </div>
      </div>
    </div>
    <template #footer>
      <button class="btn btn-outline" type="button" @click="detail.visible = false">关闭</button>
      <button
        v-if="detail.data && detail.data.status === 'TO_SHIP'"
        class="btn btn-primary"
        :class="{ 'is-disabled': detail.data.shippingBlocked }"
        type="button"
        :aria-disabled="!!detail.data.shippingBlocked"
        :data-tip="detail.data.shippingBlocked ? '存在进行中的售后，不能发货' : ''"
        @click="!detail.data.shippingBlocked && openShip([detail.data])"
      >立即发货</button>
    </template>
  </el-dialog>

  <el-dialog v-model="shipDialog.visible" :title="shipDialog.orders.length > 1 ? `批量发货（${shipDialog.orders.length} 单）` : '订单发货'" width="560px">
    <div class="ship-form">
      <label class="field">
        <span>物流公司</span>
        <select v-model="shipDialog.company">
          <option v-for="c in companies" :key="c" :value="c">{{ c }}</option>
        </select>
      </label>
      <label v-for="o in shipDialog.orders" :key="o.subOrderNo" class="field">
        <span>{{ o.subOrderNo }}</span>
        <input v-model="shipDialog.numbers[o.subOrderNo]" type="text" placeholder="物流单号" />
      </label>
    </div>
    <template #footer>
      <button class="btn btn-outline" type="button" @click="shipDialog.visible = false">取消</button>
      <button class="btn btn-primary" type="button" :disabled="shipDialog.submitting" @click="submitShip">{{ shipDialog.submitting ? '提交中…' : '确认发货' }}</button>
    </template>
  </el-dialog>
</template>

<style scoped>
.order-detail { display: flex; flex-direction: column; gap: 8px; font-size: 13px; }
.od-row { display: flex; justify-content: space-between; gap: 16px; padding: 6px 0; border-bottom: 1px dashed var(--border); }
.od-row > span:first-child { color: var(--sub); flex: none; }
.od-row b { text-align: right; word-break: break-all; }
.od-items { margin-top: 10px; display: flex; flex-direction: column; gap: 8px; }
.od-item { display: flex; align-items: center; gap: 10px; background: var(--surface-warm); border-radius: 10px; padding: 8px 10px; }
.od-item .thumb { width: 40px; height: 40px; border-radius: 8px; object-fit: cover; }
.od-item div { flex: 1; min-width: 0; }
.od-item b { display: block; font-size: 12.5px; }
.od-item span { color: var(--sub); font-size: 11.5px; }
.ship-form { display: flex; flex-direction: column; gap: 12px; }
.ship-form .field { display: flex; flex-direction: column; gap: 6px; font-size: 12.5px; color: var(--sub); }
.ship-form input, .ship-form select { height: 36px; padding: 0 10px; border: 1px solid var(--border-strong); border-radius: 9px; background: #fff; color: var(--ink); font-size: 13px; }
.ship-form input:focus, .ship-form select:focus { outline: none; border-color: var(--primary); box-shadow: 0 0 0 3px rgba(227, 93, 47, .1); }
.tag-btn { border: none; cursor: pointer; }
</style>
