<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, Goods, List, Setting, Warning } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { getMerchantDashboard, type MerchantDashboard } from '@/api/dashboard'
import { getTodoCounts } from '@/api/notifications'

const auth = useAuthStore()
const router = useRouter()

const store = computed(() => auth.store)
const ready = computed(() => !!auth.store)
const dash = ref<MerchantDashboard | null>(null)
const loading = ref(false)

const maxSales = computed(() => Math.max(1, ...(dash.value?.trend.map((p) => p.salesAmount) ?? [0])))

const roleLabel = computed(() => {
  const key = auth.user?.roleKey
  if (key === 'MERCHANT_ADMIN') return '商家管理员'
  if (key === 'MERCHANT_MANAGER') return '商家经理'
  if (key === 'MERCHANT_STAFF') return '商家员工'
  return key || '—'
})

const tasks = computed(() => [
  { title: '发布商品', desc: '维护 SPU/SKU、图片与上下架', path: '/products', icon: Goods },
  { title: '处理订单', desc: '待发货订单与物流信息', path: '/orders', icon: List },
  { title: '完善店铺', desc: '店铺名称、Logo 与简介', path: '/store', icon: Setting },
])

async function loadDashboard() {
  loading.value = true
  try {
    dash.value = await getMerchantDashboard()
  } catch {
    /* 看板失败不影响店铺状态展示 */
  } finally {
    loading.value = false
  }
}

async function loadTodoCounts() {
  try {
    await getTodoCounts()
  } catch { /* 静默 */ }
}

onMounted(async () => {
  if (!auth.user) await auth.loadProfile()
  if (!auth.store) await auth.loadStore()
  await Promise.all([loadDashboard(), loadTodoCounts()])
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <h1>你好，{{ auth.user?.merchantName || '商家' }}</h1>
      <p>店铺、商品、订单与佣金，都在这一个后台里。</p>
    </div>

    <div class="stat-grid" v-loading="loading">
      <div class="stat-card">
        <div class="k">店铺状态</div>
        <div class="v" :style="{ color: ready ? 'var(--green)' : 'var(--amber)' }">
          {{ ready ? '营业中' : '未开店' }}
          <small>{{ store?.storeName || '请先创建店铺' }}</small>
        </div>
      </div>
      <div class="stat-card">
        <div class="k">商品</div>
        <div class="v">{{ dash?.productTotal ?? 0 }} <small>件 · 在售 {{ dash?.productOnSale ?? 0 }}</small></div>
      </div>
      <div class="stat-card">
        <div class="k">今日订单</div>
        <div class="v">{{ dash?.orderToday ?? 0 }} <small>笔 · 待发货 {{ dash?.orderToShip ?? 0 }}</small></div>
      </div>
      <div class="stat-card">
        <div class="k">今日销售额</div>
        <div class="v">¥{{ (dash?.salesToday ?? 0).toFixed(2) }} <small>累计 ¥{{ (dash?.salesTotal ?? 0).toFixed(2) }}</small></div>
      </div>
      <div class="stat-card">
        <div class="k">佣金</div>
        <div class="v">¥{{ (dash?.commissionTotal ?? 0).toFixed(2) }} <small>已结算 ¥{{ (dash?.commissionSettled ?? 0).toFixed(2) }}</small></div>
      </div>
      <div class="stat-card">
        <div class="k">待处理</div>
        <div class="v">{{ (dash?.afterSalePending ?? 0) + (dash?.orderToShip ?? 0) }} <small>售后 {{ dash?.afterSalePending ?? 0 }} · 待发货 {{ dash?.orderToShip ?? 0 }}</small></div>
      </div>
    </div>

    <div class="card trend-card">
      <div class="card-head">
        <h2>近 7 天销售趋势</h2>
        <span class="meta">按子订单口径 · PAID/SHIPPED/COMPLETED</span>
      </div>
      <div class="trend">
        <div v-for="p in dash?.trend ?? []" :key="p.statDate" class="trend-col">
          <div class="trend-bar-wrap">
            <div class="trend-bar" :style="{ height: `${Math.round((p.salesAmount / maxSales) * 100)}%` }" />
          </div>
          <div class="trend-amount">¥{{ Math.round(p.salesAmount) }}</div>
          <div class="trend-date">{{ p.statDate.slice(5) }}</div>
          <div class="trend-count">{{ p.orderCount }} 单</div>
        </div>
        <div v-if="!dash?.trend?.length" class="trend-empty meta">暂无趋势数据</div>
      </div>
    </div>

    <div class="card" v-if="!ready">
      <h2>先创建你的店铺</h2>
      <p style="color: var(--muted); font-size: 13px; margin: 0 0 14px">
        商品、订单、佣金都挂在店铺下。店铺名称之后可以随时修改。
      </p>
      <el-button type="primary" @click="router.push('/store')">去创建店铺</el-button>
    </div>

    <div class="card">
      <h2>下一步任务</h2>
      <div class="task-list">
        <div v-for="t in tasks" :key="t.title" class="task-item" @click="router.push(t.path)">
          <div class="task-icon"><el-icon><component :is="t.icon" /></el-icon></div>
          <div class="task-copy">
            <b>{{ t.title }}</b>
            <small>{{ t.desc }}</small>
          </div>
          <el-icon class="task-arrow"><ArrowRight /></el-icon>
        </div>
        <div class="task-item" @click="router.push('/penalties')">
          <div class="task-icon"><el-icon><Warning /></el-icon></div>
          <div class="task-copy">
            <b>查看处罚记录</b>
            <small>平台发出的警告、暂停营业与封禁</small>
          </div>
          <el-icon class="task-arrow"><ArrowRight /></el-icon>
        </div>
      </div>
    </div>

    <div class="card">
      <h2>账号信息</h2>
      <div class="kv">
        <div class="kv-row"><span>商家名称</span><b>{{ auth.user?.merchantName }}</b></div>
        <div class="kv-row"><span>登录账号</span><b class="mono">{{ auth.user?.username }}</b></div>
        <div class="kv-row"><span>角色</span><b>{{ roleLabel }}</b></div>
        <div class="kv-row"><span>可用权限</span><b>{{ auth.permissions.length }} 项</b></div>
        <div class="kv-row"><span>入驻时间</span><b>{{ auth.user?.createTime?.replace('T', ' ').slice(0, 16) }}</b></div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.stat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 640px) { .stat-grid { grid-template-columns: 1fr; } }

.trend-card { overflow: hidden; }
.card-head { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; margin-bottom: 18px; }
.card-head h2 { margin: 0; }
.trend { display: flex; align-items: flex-end; gap: 14px; height: 190px; padding-top: 8px; }
.trend-col { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 6px; height: 100%; justify-content: flex-end; }
.trend-bar-wrap { flex: 1; width: 100%; display: flex; align-items: flex-end; justify-content: center; }
.trend-bar { width: min(42px, 70%); min-height: 2px; border-radius: 6px 6px 0 0; background: linear-gradient(180deg, var(--accent), #f0a272); }
.trend-amount { font-size: 11px; color: var(--muted); font-variant-numeric: tabular-nums; }
.trend-date { font-size: 11px; color: var(--meta); }
.trend-count { font-size: 10px; color: var(--meta); }
.trend-empty { flex: 1; text-align: center; }

.task-list { display: grid; gap: 10px; }
.task-item { display: flex; align-items: center; gap: 12px; padding: 14px 16px; border: 1px solid var(--border); border-radius: 10px; cursor: pointer; transition: border-color .15s, background .15s; }
.task-item:hover { border-color: var(--accent); background: #fffaf7; }
.task-icon { width: 34px; height: 34px; border-radius: 9px; background: var(--accent-soft); color: var(--accent-deep); display: grid; place-items: center; }
.task-copy { flex: 1; min-width: 0; }
.task-copy b { display: block; font-size: 13.5px; }
.task-copy small { color: var(--muted); font-size: 12px; }
.task-arrow { color: var(--meta); }
.kv { display: grid; gap: 10px; }
.kv-row { display: flex; justify-content: space-between; font-size: 13px; color: var(--muted); padding-bottom: 10px; border-bottom: 1px dashed var(--border); }
.kv-row:last-child { border-bottom: none; padding-bottom: 0; }
.kv-row b { color: var(--fg); font-weight: 600; }
</style>
