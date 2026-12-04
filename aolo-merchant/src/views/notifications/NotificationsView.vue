<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { CircleCheck } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import { listProducts } from '@/api/products'
import { listMerchantOrders } from '@/api/orders'
import type { ProductMerchant } from '@/api/product-types'
import type { MerchantOrder } from '@/api/order-types'
import { formatDateTime, formatMoney } from '@/utils/format'

const router = useRouter()
const loading = ref(true)
const pendingProducts = ref<ProductMerchant[]>([])
const pendingCount = ref(0)
const toShipOrders = ref<MerchantOrder[]>([])
const toShipCount = ref(0)

async function load() {
  loading.value = true
  try {
    const [products, orders] = await Promise.all([
      listProducts({ auditStatus: 'PENDING', pageNum: 1, pageSize: 5 }),
      listMerchantOrders({ status: 'TO_SHIP', pageNum: 1, pageSize: 5 }),
    ])
    pendingProducts.value = products.list
    pendingCount.value = products.total
    toShipOrders.value = orders.list
    toShipCount.value = orders.total
  } catch { /* interceptor 已提示 */ } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <p class="eyebrow">INBOX</p>
        <h1>通知</h1>
        <p class="page-sub">待办事项汇总在这里，处理完会自动消失。</p>
      </div>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>

    <div class="todo-grid" v-loading="loading">
      <section class="card todo-card">
        <header class="todo-head">
          <div>
            <h2>商品待审核</h2>
            <p>提交后等待平台审核，通过后即可上架。</p>
          </div>
          <span class="todo-count">{{ pendingCount }}</span>
        </header>
        <div v-if="pendingProducts.length" class="todo-list">
          <button
            v-for="item in pendingProducts"
            :key="item.id"
            class="todo-row"
            @click="router.push(`/products/${item.id}/edit`)"
          >
            <img class="thumb" :src="item.mainImage || '/logo.svg'" alt="" />
            <div class="todo-main">
              <div class="todo-name">{{ item.name }}</div>
              <div class="todo-meta">提交于 {{ formatDateTime(item.updateTime) }}</div>
            </div>
            <span class="status-pill warn">待审核</span>
          </button>
        </div>
        <div v-else class="todo-empty">
          <el-icon :size="22"><CircleCheck /></el-icon>
          <p>没有待审核的商品</p>
        </div>
        <footer class="todo-foot">
          <span class="link" @click="router.push('/products')">去商品管理 →</span>
        </footer>
      </section>

      <section class="card todo-card">
        <header class="todo-head">
          <div>
            <h2>订单待发货</h2>
            <p>买家已付款，填写物流信息后完成发货。</p>
          </div>
          <span class="todo-count">{{ toShipCount }}</span>
        </header>
        <div v-if="toShipOrders.length" class="todo-list">
          <button
            v-for="order in toShipOrders"
            :key="order.subOrderNo"
            class="todo-row"
            @click="router.push('/orders')"
          >
            <div class="todo-main">
              <div class="todo-name">{{ order.items?.[0]?.productName || '订单' }} 等 {{ order.items?.length || 0 }} 件</div>
              <div class="todo-meta">{{ order.subOrderNo }} · {{ order.receiverName }} · {{ formatMoney(order.payAmount) }}</div>
            </div>
            <span class="status-pill warn">待发货</span>
          </button>
        </div>
        <div v-else class="todo-empty">
          <el-icon :size="22"><CircleCheck /></el-icon>
          <p>没有待发货的订单</p>
        </div>
        <footer class="todo-foot">
          <span class="link" @click="router.push('/orders')">去订单管理 →</span>
        </footer>
      </section>
    </div>
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.todo-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.todo-card { padding: 0; overflow: hidden; display: flex; flex-direction: column; }
.todo-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 18px 20px 14px; border-bottom: 1px solid var(--border); }
.todo-head h2 { font-size: 15px; margin: 0 0 4px; }
.todo-head p { font-size: 12.5px; color: var(--muted); margin: 0; }
.todo-count { font-size: 24px; font-weight: 700; color: var(--accent); line-height: 1; font-variant-numeric: tabular-nums; }
.todo-list { display: flex; flex-direction: column; }
.todo-row { display: flex; align-items: center; gap: 12px; padding: 12px 20px; border: none; border-bottom: 1px solid var(--border); background: transparent; text-align: left; cursor: pointer; }
.todo-row:last-child { border-bottom: none; }
.todo-row:hover { background: #f8f7f4; }
.thumb { width: 38px; height: 38px; border-radius: 9px; object-fit: cover; background: var(--bg); flex: none; }
.todo-main { min-width: 0; flex: 1; }
.todo-name { font-size: 13.5px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.todo-meta { font-size: 11.5px; color: var(--meta); margin-top: 3px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.todo-empty { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; padding: 40px 20px; color: var(--meta); font-size: 13px; flex: 1; }
.todo-foot { margin-top: auto; padding: 12px 20px; border-top: 1px solid var(--border); }
.todo-foot .link { color: var(--accent); font-size: 12.5px; cursor: pointer; }
@media (max-width: 1000px) { .todo-grid { grid-template-columns: 1fr; } }
</style>
