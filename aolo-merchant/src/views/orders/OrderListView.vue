<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Search, Van } from '@element-plus/icons-vue'
import { ORDER_STATUS_LABEL, getMerchantOrder, listMerchantOrders, orderTone, shipMerchantOrder } from '@/api/orders'
import type { MerchantOrder } from '@/api/order-types'
import { formatDateTime, formatMoney } from '@/utils/format'

const loading = ref(false)
const rows = ref<MerchantOrder[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const status = ref('')

const tabs = [
  { value: '', label: '全部' },
  { value: 'TO_SHIP', label: '待发货' },
  { value: 'SHIPPED', label: '已发货' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'CANCELLED', label: '已取消' },
]

const drawer = reactive({
  visible: false,
  loading: false,
  data: null as MerchantOrder | null,
})

const ship = reactive({
  visible: false,
  submitting: false,
  order: null as MerchantOrder | null,
  logisticsCompany: '顺丰速运',
  logisticsNo: '',
})

const companies = ['顺丰速运', '中通快递', '圆通速递', '韵达快递', '京东物流', '邮政 EMS', '其他']

async function load() {
  loading.value = true
  try {
    const res = await listMerchantOrders({
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    })
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

onMounted(load)

function pick(value: string) {
  status.value = value
  pageNum.value = 1
  load()
}

function search() {
  pageNum.value = 1
  load()
}

async function openDetail(row: MerchantOrder) {
  drawer.visible = true
  drawer.loading = true
  drawer.data = row
  try {
    drawer.data = await getMerchantOrder(row.subOrderNo)
  } finally {
    drawer.loading = false
  }
}

function openShip(row: MerchantOrder) {
  ship.order = row
  ship.logisticsCompany = row.logisticsCompany || '顺丰速运'
  ship.logisticsNo = row.logisticsNo || ''
  ship.visible = true
}

async function submitShip() {
  if (!ship.order) return
  if (!ship.logisticsNo.trim()) {
    ElMessage.warning('请填写物流单号')
    return
  }
  ship.submitting = true
  try {
    await shipMerchantOrder(ship.order.subOrderNo, {
      logisticsCompany: ship.logisticsCompany,
      logisticsNo: ship.logisticsNo.trim(),
    })
    ElMessage.success('发货成功')
    ship.visible = false
    drawer.visible = false
    await load()
  } finally {
    ship.submitting = false
  }
}

function itemsSummary(row: MerchantOrder) {
  const count = row.items.reduce((sum, it) => sum + it.quantity, 0)
  const first = row.items[0]?.productName || '商品'
  return row.items.length > 1 ? `${first} 等 ${row.items.length} 种 / 共 ${count} 件` : `${first} × ${count}`
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <h1>订单管理</h1>
      <p>查看本店子订单、填写物流信息并发货。多店铺订单按店铺拆分，各自发货。</p>
    </div>

    <div class="filters">
      <div class="chips">
        <button v-for="tab in tabs" :key="tab.value" class="f-chip" :class="{ on: status === tab.value }" @click="pick(tab.value)">
          {{ tab.label }}
        </button>
      </div>
      <div class="filter-right">
        <el-input
          v-model="keyword"
          placeholder="搜索子订单号"
          clearable
          style="width: 230px"
          :prefix-icon="Search"
          @keyup.enter="search"
          @clear="search"
        />
        <el-button :icon="Refresh" @click="search">刷新</el-button>
      </div>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" style="width: 100%" @row-dblclick="openDetail">
        <el-table-column label="商品" min-width="260">
          <template #default="{ row }">
            <div class="prod-cell">
              <el-image :src="row.items?.[0]?.productImage || ''" fit="cover" class="prod-img">
                <template #error><div class="img-fallback">无图</div></template>
              </el-image>
              <div class="prod-main">
                <div class="prod-name">{{ itemsSummary(row) }}</div>
                <div class="prod-sub mono">{{ row.subOrderNo }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="收货人" width="140">
          <template #default="{ row }">
            <div>{{ row.receiverName }}</div>
            <div class="sub mono">{{ row.receiverPhone }}</div>
          </template>
        </el-table-column>
        <el-table-column label="实付" width="110">
          <template #default="{ row }"><span class="money">{{ formatMoney(row.payAmount) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-pill" :class="orderTone(row.status)">{{ ORDER_STATUS_LABEL[row.status] || row.status }}</span>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="165">
          <template #default="{ row }"><span class="mono sub">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <div class="ops">
              <a @click="openDetail(row)">详情</a>
              <a v-if="row.status === 'TO_SHIP'" class="primary" @click="openShip(row)">发货</a>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </div>

    <el-drawer v-model="drawer.visible" :title="drawer.data?.subOrderNo || '订单详情'" size="540px">
      <div v-loading="drawer.loading">
        <template v-if="drawer.data">
          <div class="drawer-head">
            <span class="status-pill" :class="orderTone(drawer.data.status)">{{ ORDER_STATUS_LABEL[drawer.data.status] || drawer.data.status }}</span>
            <span class="sub">主订单 {{ drawer.data.mainOrderNo }}</span>
          </div>

          <h4>收货信息</h4>
          <div class="info-grid">
            <div><span>收货人</span><b>{{ drawer.data.receiverName }}</b></div>
            <div><span>联系电话</span><b class="mono">{{ drawer.data.receiverPhone }}</b></div>
            <div class="wide"><span>地址</span><b>{{ drawer.data.receiverAddress }}</b></div>
            <div v-if="drawer.data.remark" class="wide"><span>买家备注</span><b>{{ drawer.data.remark }}</b></div>
          </div>

          <h4>商品清单</h4>
          <div class="item-list">
            <div v-for="(it, i) in drawer.data.items" :key="i" class="item">
              <el-image :src="it.productImage || ''" fit="cover" class="item-img">
                <template #error><div class="img-fallback">无图</div></template>
              </el-image>
              <div class="item-main">
                <div class="item-name">{{ it.productName }}</div>
                <div class="sub">{{ it.skuSpec || '默认规格' }}</div>
              </div>
              <div class="item-num">× {{ it.quantity }}</div>
              <div class="money">{{ formatMoney(it.totalAmount) }}</div>
            </div>
          </div>

          <h4>金额与时间</h4>
          <div class="info-grid">
            <div><span>商品金额</span><b>{{ formatMoney(drawer.data.totalAmount) }}</b></div>
            <div><span>运费</span><b>{{ formatMoney(drawer.data.shippingFee ?? 0) }}</b></div>
            <div><span>实付</span><b class="money">{{ formatMoney(drawer.data.payAmount) }}</b></div>
            <div><span>下单时间</span><b class="mono">{{ formatDateTime(drawer.data.createTime) }}</b></div>
            <div><span>支付时间</span><b class="mono">{{ formatDateTime(drawer.data.payTime) }}</b></div>
          </div>

          <template v-if="drawer.data.logisticsNo || drawer.data.shipTime">
            <h4>物流信息</h4>
            <div class="info-grid">
              <div><span>物流公司</span><b>{{ drawer.data.logisticsCompany || '—' }}</b></div>
              <div><span>物流单号</span><b class="mono">{{ drawer.data.logisticsNo || '—' }}</b></div>
              <div><span>发货时间</span><b class="mono">{{ formatDateTime(drawer.data.shipTime) }}</b></div>
              <div><span>收货时间</span><b class="mono">{{ formatDateTime(drawer.data.receiveTime) }}</b></div>
            </div>
          </template>

          <div v-if="drawer.data.status === 'TO_SHIP'" class="drawer-foot">
            <el-button type="primary" :icon="Van" @click="openShip(drawer.data)">立即发货</el-button>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="ship.visible" title="填写物流信息" width="460px">
      <el-form label-width="88px">
        <el-form-item label="物流公司">
          <el-select v-model="ship.logisticsCompany" style="width: 100%">
            <el-option v-for="c in companies" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="物流单号">
          <el-input v-model="ship.logisticsNo" maxlength="64" placeholder="请输入物流单号" />
        </el-form-item>
        <el-alert type="info" :closable="false" show-icon title="发货后子订单进入已发货，买家确认收货后完成。" />
      </el-form>
      <template #footer>
        <el-button @click="ship.visible = false">取消</el-button>
        <el-button type="primary" :loading="ship.submitting" @click="submitShip">确认发货</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.filters { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
.chips { display: flex; gap: 8px; }
.f-chip { border: 1px solid var(--border); background: #fff; color: var(--muted); border-radius: 999px; padding: 6px 14px; font-size: 12.5px; cursor: pointer; }
.f-chip.on { background: var(--fg); color: #fff; border-color: var(--fg); }
.filter-right { display: flex; gap: 10px; align-items: center; }

.prod-cell { display: flex; align-items: center; gap: 12px; }
.prod-img { width: 52px; height: 52px; border-radius: 10px; border: 1px solid var(--border); flex: none; }
.img-fallback { width: 100%; height: 100%; display: grid; place-items: center; background: #f3f4f3; color: var(--muted); font-size: 11px; }
.prod-main { min-width: 0; }
.prod-name { font-size: 13.5px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.prod-sub { font-size: 11.5px; color: var(--meta); margin-top: 3px; }
.sub { color: var(--muted); font-size: 12px; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; }
.money { color: var(--accent-deep); font-weight: 600; }
.ops { display: flex; gap: 12px; }
.ops a { color: var(--accent); cursor: pointer; font-size: 13px; }
.ops a.primary { font-weight: 600; }
.pager { padding: 12px 14px; display: flex; justify-content: flex-end; }

.drawer-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 16px; }
h4 { margin: 22px 0 10px; font-size: 13px; color: var(--muted); font-weight: 600; }
.info-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px 18px; font-size: 13px; }
.info-grid > div { display: flex; flex-direction: column; gap: 3px; }
.info-grid .wide { grid-column: span 2; }
.info-grid span { color: var(--meta); font-size: 12px; }
.info-grid b { font-weight: 500; }
.item-list { display: flex; flex-direction: column; gap: 10px; }
.item { display: flex; align-items: center; gap: 12px; border: 1px solid var(--border); border-radius: 10px; padding: 10px 12px; }
.item-img { width: 46px; height: 46px; border-radius: 8px; flex: none; }
.item-main { flex: 1; min-width: 0; }
.item-name { font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.item-num { color: var(--muted); font-size: 12.5px; }
.drawer-foot { margin-top: 26px; display: flex; justify-content: flex-end; }
</style>
