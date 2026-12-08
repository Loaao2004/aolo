<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getDashboardOverview, type PlatformDashboard } from '@/api/governance'
import { formatMoney } from '@/utils/format'

const loading = ref(false)
const data = ref<PlatformDashboard | null>(null)

const maxSales = computed(() => Math.max(1, ...(data.value?.trend ?? []).map((p) => p.salesAmount)))

function shortDate(value: string) {
  return value.slice(5)
}

async function load() {
  loading.value = true
  try {
    data.value = await getDashboardOverview()
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Overview</span>
        <h1 class="page-title">数据看板</h1>
        <p class="page-sub">平台交易、商家与商品审核的实时概况。</p>
      </div>
      <div class="page-actions">
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <div v-loading="loading" class="dashboard">
      <section class="kpi-grid">
        <div class="kpi">
          <span class="kpi-label">商家总数</span>
          <span class="kpi-value">{{ data?.merchantTotal ?? 0 }}</span>
          <span class="kpi-foot">
            已通过 {{ data?.merchantApproved ?? 0 }} · 待审 {{ data?.merchantPending ?? 0 }} · 禁用 {{ data?.merchantDisabled ?? 0 }}
          </span>
        </div>
        <div class="kpi">
          <span class="kpi-label">商品总数</span>
          <span class="kpi-value">{{ data?.productTotal ?? 0 }}</span>
          <span class="kpi-foot">在售 {{ data?.productOnSale ?? 0 }} · 待审核 {{ data?.productPendingAudit ?? 0 }}</span>
        </div>
        <div class="kpi">
          <span class="kpi-label">订单总数</span>
          <span class="kpi-value">{{ data?.orderTotal ?? 0 }}</span>
          <span class="kpi-foot">今日新增 {{ data?.orderToday ?? 0 }} 笔</span>
        </div>
        <div class="kpi kpi-accent">
          <span class="kpi-label">成交总额</span>
          <span class="kpi-value">{{ formatMoney(data?.salesTotal ?? 0) }}</span>
          <span class="kpi-foot">今日 {{ formatMoney(data?.salesToday ?? 0) }}</span>
        </div>
        <div class="kpi">
          <span class="kpi-label">待处理售后</span>
          <span class="kpi-value">{{ data?.afterSalePending ?? 0 }}</span>
          <span class="kpi-foot">进入售后监管处理</span>
        </div>
      </section>

      <section class="card trend-card">
        <div class="trend-head">
          <div>
            <h2>近 7 天成交趋势</h2>
            <p class="meta">按主订单统计已支付 / 已完成订单，金额单位：元。</p>
          </div>
          <div class="legend">
            <span class="legend-dot" />销售额
            <span class="legend-line" />订单数
          </div>
        </div>
        <div class="trend">
          <div v-for="point in data?.trend ?? []" :key="point.statDate" class="trend-col">
            <div class="trend-bars">
              <div
                class="trend-bar"
                :style="{ height: `${Math.max(2, Math.round((point.salesAmount / maxSales) * 100))}%` }"
                :title="`${point.statDate} 销售额 ${formatMoney(point.salesAmount)}`"
              />
              <span class="trend-orders">{{ point.orderCount }}</span>
            </div>
            <span class="trend-date">{{ shortDate(point.statDate) }}</span>
            <span class="trend-amount">{{ formatMoney(point.salesAmount) }}</span>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.page-sub {
  margin: 6px 0 0;
  color: var(--muted);
  font-size: 13px;
}

.dashboard {
  margin-top: 20px;
  display: grid;
  gap: 16px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
}

.kpi {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 18px 20px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  background: var(--surface);
}

.kpi-accent {
  border-color: rgba(232, 85, 47, 0.35);
  background: linear-gradient(180deg, rgba(232, 85, 47, 0.06), transparent 70%), var(--surface);
}

.kpi-label {
  font-size: 12px;
  color: var(--meta);
  letter-spacing: 0.08em;
}

.kpi-value {
  font-family: var(--font-display);
  font-size: 28px;
  font-weight: 600;
  line-height: 1.1;
  color: var(--fg);
}

.kpi-foot {
  font-size: 12px;
  color: var(--muted);
}

.card {
  padding: 20px 22px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  background: var(--surface);
}

.trend-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.trend-head h2 {
  font-size: 16px;
}

.trend-head p {
  margin: 4px 0 0;
  font-size: 12px;
}

.legend {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--muted);
}

.legend-dot {
  width: 9px;
  height: 9px;
  border-radius: 2px;
  background: var(--accent);
}

.legend-line {
  width: 12px;
  height: 2px;
  background: var(--muted);
  margin-left: 10px;
}

.trend {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  height: 220px;
  margin-top: 24px;
  padding-bottom: 4px;
  border-bottom: 1px solid var(--border);
}

.trend-col {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
  height: 100%;
}

.trend-bars {
  position: relative;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  width: 100%;
  height: 100%;
}

.trend-bar {
  width: 60%;
  max-width: 42px;
  border-radius: 6px 6px 2px 2px;
  background: linear-gradient(180deg, var(--accent), rgba(232, 85, 47, 0.55));
  transition: height 0.3s ease;
}

.trend-orders {
  position: absolute;
  top: 0;
  right: 4px;
  font-size: 11px;
  color: var(--meta);
  font-family: var(--font-mono);
}

.trend-date {
  font-size: 11px;
  color: var(--meta);
}

.trend-amount {
  font-size: 11px;
  color: var(--muted);
  font-family: var(--font-mono);
}

@media (max-width: 1180px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }

  .trend {
    gap: 4px;
  }

  .trend-amount {
    display: none;
  }
}
</style>
