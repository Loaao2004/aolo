<script setup lang="ts">
import { computed } from 'vue'
import AppIcon from '@/components/AppIcon.vue'
import { useFinanceStore } from '@/stores/finance'

/**
 * 平台资金总览条：结算管理 / 提现审核共用。
 * 数据来自 /platform/finance/overview，与分页无关；审核、打款、生成后由页面调用 finance.load(true) 刷新。
 */
const props = defineProps<{ highlight?: 'settlement' | 'withdrawal' }>()

const finance = useFinanceStore()
const ov = computed(() => finance.overview)

function money(value?: number | null) {
  return Number(value ?? 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
</script>

<template>
  <section class="summary-bar fin-summary" aria-label="平台资金总览">
    <div class="summary-cell">
      <span>待审核结算单</span>
      <b class="num" :class="{ danger: props.highlight === 'settlement' && finance.pendingSettlement > 0 }">
        {{ finance.pendingSettlement }}<small>张</small>
      </b>
    </div>
    <div class="summary-cell">
      <span>待审核提现</span>
      <b class="num" :class="{ danger: props.highlight === 'withdrawal' && finance.pendingWithdrawal > 0 }">
        {{ finance.pendingWithdrawal }}<small>笔</small>
      </b>
    </div>
    <div class="summary-cell">
      <span>本月平台佣金收入</span>
      <b class="num"><span class="cur">¥</span>{{ money(ov?.monthCommissionIncome) }}</b>
    </div>
    <div class="summary-cell">
      <span>待结算佣金余额</span>
      <b class="num"><span class="cur">¥</span>{{ money(ov?.pendingCommissionAmount) }}</b>
    </div>
    <div class="summary-note">
      <AppIcon name="info" :size="13" />
      全平台口径，与分页无关；累计提现打款 ¥{{ money(Math.abs(Number(ov?.paidOutAmount ?? 0))) }}。
    </div>
  </section>
</template>

<style scoped>
.fin-summary {
  grid-template-columns: repeat(4, minmax(0, 1fr)) minmax(190px, 240px);
}

.fin-summary .summary-note {
  max-width: none;
}

@media (max-width: 1180px) {
  .fin-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .fin-summary .summary-cell:nth-child(2n) {
    border-right: 0;
  }

  .fin-summary .summary-note {
    grid-column: 1 / -1;
    max-width: none;
    padding: 8px 18px;
    border-top: 1px dashed var(--border);
  }
}

@media (max-width: 680px) {
  .fin-summary {
    grid-template-columns: minmax(0, 1fr);
  }

  .fin-summary .summary-cell {
    border-right: 0;
    border-bottom: 1px dashed var(--border);
  }

  .fin-summary .summary-note {
    border-top: 0;
  }
}
</style>
