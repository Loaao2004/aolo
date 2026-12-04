<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, Goods, List, Setting } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { listProducts } from '@/api/products'
import { getTodoCounts } from '@/api/notifications'

const auth = useAuthStore()
const router = useRouter()

const store = computed(() => auth.store)
const ready = computed(() => !!auth.store)
const productTotal = ref(0)
const toShip = ref(0)

onMounted(async () => {
  if (!auth.user) await auth.loadProfile()
  if (!auth.store) await auth.loadStore()
  try {
    const [products, todo] = await Promise.all([listProducts({ pageNum: 1, pageSize: 1 }), getTodoCounts()])
    productTotal.value = products.total || 0
    toShip.value = todo.toShipOrders
  } catch { /* 忽略概览统计失败 */ }
})

const tasks = [
  { title: '发布商品', desc: '维护 SPU/SKU、图片与上下架', path: '/products', icon: Goods },
  { title: '处理订单', desc: '待发货订单与物流信息', path: '/orders', icon: List },
  { title: '完善店铺', desc: '店铺名称、Logo 与简介', path: '/store', icon: Setting },
]
</script>

<template>
  <div class="page">
    <div class="page-head">
      <h1>你好，{{ auth.user?.merchantName || '商家' }}</h1>
      <p>店铺、商品、订单与佣金，都在这一个后台里。</p>
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <div class="k">店铺状态</div>
        <div class="v" :style="{ color: ready ? 'var(--green)' : 'var(--amber)' }">
          {{ ready ? '营业中' : '未开店' }}
          <small>{{ store?.storeName || '请先创建店铺' }}</small>
        </div>
      </div>
      <div class="stat-card">
        <div class="k">商品</div>
        <div class="v">{{ productTotal }} <small>件</small></div>
      </div>
      <div class="stat-card">
        <div class="k">待发货订单</div>
        <div class="v">{{ toShip }} <small>笔</small></div>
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
      </div>
    </div>

    <div class="card">
      <h2>账号信息</h2>
      <div class="kv">
        <div class="kv-row"><span>商家名称</span><b>{{ auth.user?.merchantName }}</b></div>
        <div class="kv-row"><span>登录账号</span><b class="mono">{{ auth.user?.username }}</b></div>
        <div class="kv-row"><span>角色</span><b>{{ auth.user?.roleKey }}</b></div>
        <div class="kv-row"><span>入驻时间</span><b>{{ auth.user?.createTime?.replace('T', ' ').slice(0, 16) }}</b></div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.task-list { display: grid; gap: 10px; }
.task-item { display: flex; align-items: center; gap: 12px; padding: 14px 16px; border: 1px solid var(--border); border-radius: 10px; cursor: pointer; transition: border-color .15s, background .15s; }
.task-item:hover { border-color: var(--accent); background: #fffaf7; }
.task-icon { width: 34px; height: 34px; border-radius: 9px; background: var(--accent-soft); color: var(--accent-deep); display: grid; place-items: center; }
.task-copy { flex: 1; min-width: 0; }
.task-copy b { display: block; font-size: 13.5px; }
.task-copy small { color: var(--muted); font-size: 12px; }
.task-tag { font-size: 11px; color: var(--meta); border: 1px solid var(--border); padding: 2px 7px; border-radius: 999px; }
.task-arrow { color: var(--meta); }
.kv { display: grid; gap: 10px; }
.kv-row { display: flex; justify-content: space-between; font-size: 13px; color: var(--muted); padding-bottom: 10px; border-bottom: 1px dashed var(--border); }
.kv-row:last-child { border-bottom: none; padding-bottom: 0; }
.kv-row b { color: var(--fg); font-weight: 600; }
</style>
