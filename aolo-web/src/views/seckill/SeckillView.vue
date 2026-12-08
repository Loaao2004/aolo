<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  createSeckillOrder,
  listSeckillActivities,
  listSeckillRecords,
  type SeckillActivity,
  type SeckillItem,
  type SeckillRecord,
} from '@/api/seckill'
import { listAddresses } from '@/api/member'
import type { Address } from '@/api/types'
import { formatMoney } from '@/utils/format'

const router = useRouter()
const tab = ref<'activities' | 'records'>('activities')
const loading = ref(false)
const activities = ref<SeckillActivity[]>([])
const records = ref<SeckillRecord[]>([])
const recordTotal = ref(0)
const recordPage = ref(1)
const recordLoading = ref(false)
const addresses = ref<Address[]>([])

const now = ref(Date.now())
let timer: number | undefined

function remainText(act: SeckillActivity, target: 'start' | 'end') {
  const end = new Date(target === 'start' ? act.startTime : act.endTime).getTime()
  const diff = end - now.value
  if (diff <= 0) return ''
  const s = Math.floor(diff / 1000)
  const d = Math.floor(s / 86400)
  const h = Math.floor((s % 86400) / 3600)
  const m = Math.floor((s % 3600) / 60)
  const sec = s % 60
  return `${d > 0 ? d + ' 天 ' : ''}${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`
}

function phaseText(act: SeckillActivity) {
  if (act.phase === 'ONGOING') return '进行中'
  if (act.phase === 'UPCOMING') return '即将开始'
  return act.phase === 'DISABLED' ? '已停用' : '已结束'
}

function phaseTone(act: SeckillActivity) {
  if (act.phase === 'ONGOING') return 'ok'
  if (act.phase === 'UPCOMING') return 'warn'
  return 'bad'
}

const buy = reactive({
  open: false,
  item: null as SeckillItem | null,
  activity: null as SeckillActivity | null,
  quantity: 1,
  addressId: undefined as number | undefined,
  submitting: false,
})

const canBuy = computed(() => buy.item && buy.activity?.phase === 'ONGOING' && buy.item.remainingStock > 0)

async function load() {
  loading.value = true
  try {
    activities.value = await listSeckillActivities()
  } finally {
    loading.value = false
  }
}

async function loadRecords() {
  recordLoading.value = true
  try {
    const res = await listSeckillRecords({ pageNum: recordPage.value, pageSize: 10 })
    records.value = res.list
    recordTotal.value = res.total
  } finally {
    recordLoading.value = false
  }
}

function switchTab(value: string) {
  tab.value = value as typeof tab.value
  if (tab.value === 'records' && !records.value.length) loadRecords()
}

async function openBuy(act: SeckillActivity, item: SeckillItem) {
  if (act.phase !== 'ONGOING') return
  if (item.remainingStock <= 0) {
    ElMessage.warning('已售罄，看看其他商品吧')
    return
  }
  buy.activity = act
  buy.item = item
  buy.quantity = 1
  buy.open = true
  if (!addresses.value.length) {
    addresses.value = (await listAddresses()) || []
  }
  const def = addresses.value.find((a) => a.isDefault) || addresses.value[0]
  buy.addressId = def?.id
}

async function submit() {
  if (!buy.item) return
  if (!canBuy.value) {
    ElMessage.warning('当前不可购买')
    return
  }
  buy.submitting = true
  try {
    const res = await createSeckillOrder(buy.item.id, {
      addressId: buy.addressId,
      quantity: buy.quantity,
      requestId: `sk-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
    })
    ElMessage.success('抢购成功，请尽快支付')
    buy.open = false
    router.push(`/pay/${res.orderNo}`)
  } finally {
    buy.submitting = false
  }
}

onMounted(() => {
  load()
  timer = window.setInterval(() => (now.value = Date.now()), 1000)
})
onBeforeUnmount(() => timer && window.clearInterval(timer))
</script>

<template>
  <div class="container page">
    <div class="page-head">
      <div>
        <div class="eyebrow">LIMITED OFFER</div>
        <h1>限时秒杀</h1>
        <p class="page-sub">平台审核商品，限时低价。库存有限，先到先得。</p>
      </div>
      <el-button @click="router.push('/orders')">我的订单</el-button>
    </div>

    <div class="tabs">
      <button class="tab" :class="{ on: tab === 'activities' }" @click="switchTab('activities')">秒杀专场</button>
      <button class="tab" :class="{ on: tab === 'records' }" @click="switchTab('records')">我的抢购</button>
    </div>

    <template v-if="tab === 'activities'">
      <div v-loading="loading">
        <div v-if="!activities.length && !loading" class="empty card">
          <p>当前没有进行中的秒杀，稍后再来看看。</p>
        </div>
        <section v-for="act in activities" :key="act.id" class="card block">
          <div class="act-head">
            <div>
              <div class="act-title">{{ act.name }}</div>
              <div class="meta">{{ act.description || '平台自营秒杀，售完即止' }}</div>
            </div>
            <div class="act-time">
              <span class="pill" :class="phaseTone(act)">{{ phaseText(act) }}</span>
              <span v-if="act.phase === 'ONGOING'" class="count mono">距结束 {{ remainText(act, 'end') }}</span>
              <span v-else-if="act.phase === 'UPCOMING'" class="count mono">距开始 {{ remainText(act, 'start') }}</span>
            </div>
          </div>

          <div class="items">
            <div v-for="item in act.items" :key="item.id" class="item">
              <img :src="item.productImage || '/logo.svg'" :alt="item.productName" />
              <div class="item-main">
                <router-link :to="`/products/${item.productId}`" class="name">{{ item.productName }}</router-link>
                <div class="meta">{{ item.skuSpec }}</div>
                <div class="stock meta">剩余 {{ item.remainingStock }} 件 · 每人限 {{ item.perMemberLimit }} 件</div>
              </div>
              <div class="item-price">
                <div class="seckill">{{ formatMoney(item.seckillPrice) }}</div>
                <div class="origin">¥{{ formatMoney(item.originalPrice) }}</div>
              </div>
              <el-button
                type="primary"
                :disabled="act.phase !== 'ONGOING' || item.remainingStock <= 0"
                @click="openBuy(act, item)"
              >
                {{ item.remainingStock <= 0 ? '已售罄' : act.phase === 'ONGOING' ? '立即抢购' : phaseText(act) }}
              </el-button>
            </div>
          </div>
        </section>
      </div>
    </template>

    <template v-else>
      <div class="card block" v-loading="recordLoading">
        <el-table :data="records" empty-text="还没有抢购记录">
          <el-table-column label="活动" prop="activityName" min-width="140" />
          <el-table-column label="商品" min-width="220">
            <template #default="{ row }">
              <div class="rec-product">
                <img :src="row.productImage || '/logo.svg'" :alt="row.productName" />
                <div>
                  <div>{{ row.productName }}</div>
                  <div class="meta">{{ row.skuSpec }}</div>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="数量" prop="quantity" width="70" />
          <el-table-column label="金额" width="110">
            <template #default="{ row }">{{ formatMoney(row.totalAmount) }}</template>
          </el-table-column>
          <el-table-column label="订单状态" width="100">
            <template #default="{ row }"><span class="pill draft">{{ row.orderStatus }}</span></template>
          </el-table-column>
          <el-table-column label="下单时间" prop="createTime" min-width="160" />
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <router-link :to="`/orders/${row.orderNo}`" class="link">查看订单</router-link>
            </template>
          </el-table-column>
        </el-table>
        <div class="pager">
          <span class="meta">共 {{ recordTotal }} 条</span>
          <el-pagination
            v-model:current-page="recordPage"
            :total="recordTotal"
            :page-size="10"
            layout="prev, pager, next"
            @current-change="loadRecords"
          />
        </div>
      </div>
    </template>

    <el-dialog v-model="buy.open" title="确认抢购" width="460px">
      <div v-if="buy.item" class="buy-card">
        <img :src="buy.item.productImage || '/logo.svg'" :alt="buy.item.productName" />
        <div>
          <div class="buy-name">{{ buy.item.productName }}</div>
          <div class="meta">{{ buy.item.skuSpec }}</div>
          <div class="buy-price">
            <b>{{ formatMoney(buy.item.seckillPrice) }}</b>
            <span class="meta">剩余 {{ buy.item.remainingStock }} 件</span>
          </div>
        </div>
      </div>
      <el-form label-position="top" style="margin-top: 14px">
        <el-form-item label="收货地址">
          <el-select v-model="buy.addressId" placeholder="请选择地址" style="width: 100%">
            <el-option v-for="a in addresses" :key="a.id" :value="a.id" :label="`${a.receiverName} · ${a.province}${a.city}${a.district}${a.detailAddress}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number
            v-model="buy.quantity"
            :min="1"
            :max="Math.min(buy.item?.remainingStock || 1, buy.item?.perMemberLimit || 1)"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="buy.open = false">取消</el-button>
        <el-button type="primary" :loading="buy.submitting" :disabled="!canBuy" @click="submit">提交订单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; margin-bottom: 8px; }
.eyebrow { font-size: 11px; font-weight: 800; letter-spacing: 0.18em; color: var(--accent); margin-bottom: 8px; }
.tabs { display: flex; gap: 6px; margin: 16px 0; }
.tab { border: 0; background: none; padding: 6px 2px; margin-right: 18px; font-size: 14px; color: var(--muted); border-bottom: 2px solid transparent; cursor: pointer; }
.tab.on { color: var(--accent); border-color: var(--accent); font-weight: 600; }
.block { padding: 18px 22px; margin-bottom: 16px; }
.act-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; padding-bottom: 12px; border-bottom: 1px solid var(--border); }
.act-title { font-size: 17px; font-weight: 700; color: var(--fg); }
.act-time { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; justify-content: flex-end; }
.count { font-size: 12px; color: var(--accent); background: var(--accent-soft); padding: 3px 8px; border-radius: 999px; }
.items { display: flex; flex-direction: column; }
.item { display: flex; align-items: center; gap: 14px; padding: 14px 0; border-bottom: 1px solid var(--border); }
.item:last-child { border-bottom: 0; }
.item img { width: 64px; height: 64px; border-radius: 10px; object-fit: cover; background: #f4f2ee; }
.item-main { flex: 1; min-width: 0; }
.name { font-size: 14px; font-weight: 600; color: var(--fg); text-decoration: none; }
.name:hover { color: var(--accent); }
.stock { color: var(--accent); }
.item-price { text-align: right; min-width: 90px; }
.seckill { font-size: 20px; font-weight: 800; color: var(--accent); }
.origin { font-size: 12px; color: var(--meta); text-decoration: line-through; }
.empty { padding: 48px 0; text-align: center; color: var(--muted); }
.rec-product { display: flex; align-items: center; gap: 10px; }
.rec-product img { width: 42px; height: 42px; border-radius: 8px; object-fit: cover; background: #f4f2ee; }
.pager { display: flex; justify-content: space-between; align-items: center; padding-top: 12px; }
.buy-card { display: flex; gap: 12px; background: #faf9f7; border-radius: 10px; padding: 12px; }
.buy-card img { width: 72px; height: 72px; border-radius: 10px; object-fit: cover; }
.buy-name { font-weight: 600; }
.buy-price { display: flex; align-items: baseline; gap: 10px; margin-top: 6px; }
.buy-price b { font-size: 20px; color: var(--accent); }
.link { color: var(--accent); text-decoration: none; }

@media (max-width: 720px) {
  .page-head { flex-direction: column; align-items: stretch; gap: 10px; }
  .act-head { flex-direction: column; gap: 10px; }
  .act-time { justify-content: flex-start; }
  .item { flex-wrap: wrap; row-gap: 10px; }
  .item img { width: 56px; height: 56px; }
  .item-main { flex: 1 1 55%; }
  .item-price { margin-left: 70px; }
  .item :deep(.el-button) { width: 100%; }
}
</style>
