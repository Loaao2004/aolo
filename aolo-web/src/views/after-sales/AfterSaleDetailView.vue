<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import {
  AFTER_SALE_ACTION_LABEL,
  AFTER_SALE_STATUS_LABEL,
  AFTER_SALE_STATUS_TONE,
  AFTER_SALE_TYPE_LABEL,
  REFUND_STATUS_LABEL,
  arbitrateAfterSale,
  cancelAfterSale,
  getAfterSale,
  returnAfterSale,
  type AfterSaleDetail,
} from '@/api/after-sales'
import { formatDateTime, formatMoney } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const afterSaleNo = route.params.afterSaleNo as string
const detail = ref<AfterSaleDetail | null>(null)
const loading = ref(true)

const returnVisible = ref(false)
const returnForm = ref({ logisticsCompany: '顺丰速运', logisticsNo: '' })
const arbitrateVisible = ref(false)
const arbitrateRemark = ref('')
const acting = ref(false)

const canCancel = computed(() => detail.value?.status === 'PENDING_MERCHANT')
const canReturn = computed(() => detail.value?.status === 'WAIT_BUYER_RETURN')
const canArbitrate = computed(() => detail.value?.status === 'MERCHANT_REJECTED')
const refundDone = computed(() => detail.value?.status === 'COMPLETED')

async function load() {
  loading.value = true
  try {
    detail.value = await getAfterSale(afterSaleNo)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

async function cancel() {
  try {
    await ElMessageBox.confirm('撤销后本次售后申请关闭，可以重新申请。确认撤销？', '撤销售后', {
      confirmButtonText: '确认撤销',
      cancelButtonText: '再想想',
      type: 'warning',
    })
  } catch { return }
  acting.value = true
  try {
    await cancelAfterSale(afterSaleNo)
    ElMessage.success('已撤销售后申请')
    load()
  } finally {
    acting.value = false
  }
}

async function submitReturn() {
  if (!returnForm.value.logisticsNo.trim()) {
    ElMessage.warning('请填写退货物流单号')
    return
  }
  acting.value = true
  try {
    await returnAfterSale(afterSaleNo, {
      logisticsCompany: returnForm.value.logisticsCompany.trim(),
      logisticsNo: returnForm.value.logisticsNo.trim(),
    })
    ElMessage.success('退货物流已提交')
    returnVisible.value = false
    load()
  } finally {
    acting.value = false
  }
}

async function submitArbitrate() {
  if (!arbitrateRemark.value.trim()) {
    ElMessage.warning('请填写申请说明')
    return
  }
  acting.value = true
  try {
    await arbitrateAfterSale(afterSaleNo, { remark: arbitrateRemark.value.trim() })
    ElMessage.success('已申请平台介入')
    arbitrateVisible.value = false
    load()
  } finally {
    acting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="container page">
    <div class="crumb">
      <router-link to="/after-sales"><el-icon><ArrowLeft /></el-icon> 退款/售后</router-link>
      <span>/</span>
      <span>{{ afterSaleNo }}</span>
    </div>

    <div v-if="loading" class="card" v-loading="true" style="height: 220px" />

    <div v-else-if="!detail" class="card empty">
      <h2>售后单不存在</h2>
      <p>可能已被撤销或不属于当前账号。</p>
      <el-button @click="router.push('/after-sales')">返回列表</el-button>
    </div>

    <template v-else>
      <div class="card head-card">
        <div>
          <div class="head-row">
            <span class="pill" :class="AFTER_SALE_STATUS_TONE[detail.status] || 'gray'">
              {{ AFTER_SALE_STATUS_LABEL[detail.status] || detail.status }}
            </span>
            <span class="type">{{ AFTER_SALE_TYPE_LABEL[detail.type] || detail.type }}</span>
          </div>
          <div class="no mono">{{ detail.afterSaleNo }}</div>
          <div class="meta">
            申请于 {{ formatDateTime(detail.createTime) }} · 订单 {{ detail.orderNo }} · 子单 {{ detail.subOrderNo }}
          </div>
        </div>
        <div class="amount">
          <span>退款金额</span>
          <b>{{ formatMoney(detail.refundAmount) }}</b>
        </div>
      </div>

      <div class="grid">
        <div class="main">
          <section class="card block">
            <div class="block-head">售后商品</div>
            <div v-for="item in detail.items" :key="item.orderItemId" class="item">
              <img :src="item.productImage || '/logo.svg'" :alt="item.productName" />
              <div class="item-main">
                <div class="name">{{ item.productName }}</div>
                <div class="meta">{{ item.skuSpec }}</div>
              </div>
              <div class="item-side">
                <div class="meta">× {{ item.quantity }}</div>
                <div class="price">{{ formatMoney(item.refundAmount) }}</div>
              </div>
            </div>
            <div class="kv"><span>申请原因</span><strong>{{ detail.reason || '—' }}</strong></div>
            <div v-if="detail.description" class="kv"><span>补充说明</span><strong>{{ detail.description }}</strong></div>
            <div v-if="detail.images?.length" class="images">
              <el-image
                v-for="img in detail.images"
                :key="img"
                :src="img"
                :preview-src-list="detail.images"
                fit="cover"
                class="thumb"
              />
            </div>
            <div v-if="detail.returnLogisticsNo" class="kv">
              <span>退货物流</span>
              <strong>{{ detail.returnLogisticsCompany }} {{ detail.returnLogisticsNo }}</strong>
            </div>
            <div v-if="detail.merchantRemark" class="kv"><span>商家说明</span><strong>{{ detail.merchantRemark }}</strong></div>
            <div v-if="detail.platformRemark" class="kv"><span>平台说明</span><strong>{{ detail.platformRemark }}</strong></div>
          </section>

          <section class="card block">
            <div class="block-head">处理进度</div>
            <div class="timeline">
              <div v-for="(log, idx) in detail.logs" :key="idx" class="tl-item">
                <span class="tl-dot" :class="{ on: idx === detail.logs.length - 1 }" />
                <div class="tl-main">
                  <div class="tl-title">
                    {{ AFTER_SALE_ACTION_LABEL[log.action] || log.action }}
                    <span v-if="log.toStatus" class="meta">
                      · {{ AFTER_SALE_STATUS_LABEL[log.toStatus] || log.toStatus }}
                    </span>
                  </div>
                  <div class="meta">{{ formatDateTime(log.createTime) }}</div>
                  <div v-if="log.remark" class="tl-remark">{{ log.remark }}</div>
                </div>
              </div>
            </div>
          </section>
        </div>

        <aside class="side card">
          <div class="side-title">退款信息</div>
          <div class="kv"><span>退款状态</span><strong>{{ detail.refund ? (REFUND_STATUS_LABEL[detail.refund.status] || detail.refund.status) : '尚未退款' }}</strong></div>
          <div v-if="detail.refund" class="kv"><span>退款单号</span><strong class="mono">{{ detail.refund.refundNo }}</strong></div>
          <div v-if="detail.refund?.refundTime" class="kv"><span>退款时间</span><strong>{{ formatDateTime(detail.refund.refundTime) }}</strong></div>
          <div class="total"><span>退款金额</span><span class="price">{{ formatMoney(detail.refundAmount) }}</span></div>

          <template v-if="canCancel">
            <el-button :loading="acting" class="side-btn" @click="cancel">撤销申请</el-button>
          </template>
          <template v-else-if="canReturn">
            <el-button type="primary" class="side-btn" @click="returnVisible = true">填写退货物流</el-button>
          </template>
          <template v-else-if="canArbitrate">
            <el-button type="primary" class="side-btn" @click="arbitrateVisible = true">申请平台介入</el-button>
          </template>
          <div v-else-if="refundDone" class="done-tip">退款已完成，款项将原路退回。</div>
          <div v-else class="wait-tip">等待对方处理，请留意进度。</div>

          <el-button class="side-btn plain" @click="router.push('/after-sales')">返回售后列表</el-button>
        </aside>
      </div>

      <el-dialog v-model="returnVisible" title="填写退货物流" width="440px">
        <el-form label-position="top">
          <el-form-item label="物流公司">
            <el-input v-model="returnForm.logisticsCompany" maxlength="64" />
          </el-form-item>
          <el-form-item label="物流单号">
            <el-input v-model="returnForm.logisticsNo" maxlength="64" placeholder="请输入退货物流单号" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="returnVisible = false">取消</el-button>
          <el-button type="primary" :loading="acting" @click="submitReturn">提交</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="arbitrateVisible" title="申请平台介入" width="480px">
        <p class="meta" style="margin-top: 0">商家已拒绝本次售后，你可以说明情况请平台仲裁。</p>
        <el-input v-model="arbitrateRemark" type="textarea" :rows="5" maxlength="500" show-word-limit placeholder="请描述问题和你的诉求" />
        <template #footer>
          <el-button @click="arbitrateVisible = false">取消</el-button>
          <el-button type="primary" :loading="acting" @click="submitArbitrate">提交申请</el-button>
        </template>
      </el-dialog>
    </template>
  </div>
</template>

<style scoped>
.crumb { display: flex; align-items: center; gap: 8px; margin-bottom: 16px; font-size: 13px; color: var(--muted); }
.crumb a { display: inline-flex; align-items: center; gap: 4px; color: var(--muted); }
.head-card { display: flex; justify-content: space-between; align-items: flex-start; padding: 20px 24px; margin-bottom: 18px; }
.head-row { display: flex; gap: 10px; align-items: center; margin-bottom: 8px; }
.type { font-size: 11px; padding: 2px 8px; border-radius: 999px; background: #f4f2ee; color: var(--muted); }
.no { font-size: 20px; font-weight: 700; letter-spacing: .01em; }
.amount { text-align: right; }
.amount span { display: block; color: var(--muted); font-size: 12px; margin-bottom: 4px; }
.amount b { font-size: 26px; color: var(--accent-dark); }
.grid { display: grid; grid-template-columns: 1fr 300px; gap: 18px; align-items: start; }
.main { display: flex; flex-direction: column; gap: 16px; }
.block { padding: 18px 22px; }
.block-head { font-weight: 600; margin-bottom: 14px; }
.item { display: flex; gap: 12px; align-items: center; padding: 10px 0; border-bottom: 1px dashed var(--border); }
.item:last-of-type { border-bottom: none; }
.item img { width: 52px; height: 52px; border-radius: 8px; object-fit: cover; background: #f6f5f2; }
.item-main { flex: 1; min-width: 0; }
.name { font-size: 13.5px; font-weight: 600; }
.item-side { text-align: right; }
.price { color: var(--accent-dark); font-weight: 600; }
.kv { display: flex; justify-content: space-between; gap: 20px; padding: 9px 0; border-bottom: 1px dashed var(--border); font-size: 13px; }
.kv:last-child { border-bottom: none; }
.kv span { color: var(--muted); }
.kv strong { font-weight: 500; text-align: right; word-break: break-all; }
.images { display: flex; gap: 10px; padding: 10px 0; }
.thumb { width: 72px; height: 72px; border-radius: 8px; }
.timeline { display: flex; flex-direction: column; gap: 14px; }
.tl-item { display: flex; gap: 10px; }
.tl-dot { width: 9px; height: 9px; border-radius: 50%; background: #d8d4cc; margin-top: 5px; flex: none; }
.tl-dot.on { background: var(--accent); box-shadow: 0 0 0 4px var(--accent-soft); }
.tl-title { font-size: 13.5px; font-weight: 600; }
.tl-remark { margin-top: 4px; font-size: 12.5px; color: var(--muted); background: #faf9f7; border-radius: 8px; padding: 8px 10px; }
.side { padding: 18px 20px; }
.side-title { font-weight: 600; margin-bottom: 10px; }
.total { display: flex; justify-content: space-between; align-items: baseline; padding: 12px 0; border-top: 1px solid var(--border); margin-top: 6px; }
.total span { color: var(--muted); font-size: 13px; }
.total .price { font-size: 22px; }
.side-btn { width: 100%; margin: 10px 0 0; }
.side-btn.plain { margin-top: 10px; }
.done-tip { margin-top: 12px; padding: 10px 12px; background: var(--green-soft); color: var(--green); border-radius: 8px; font-size: 13px; }
.wait-tip { margin-top: 12px; font-size: 12.5px; color: var(--muted); }
.empty { padding: 44px; text-align: center; }

@media (max-width: 960px) {
  .grid { grid-template-columns: 1fr; }
  .side { order: 2; }
}
@media (max-width: 720px) {
  .head-card { flex-direction: column; gap: 12px; padding: 18px; }
  .head-card .amount { text-align: left; }
  .head-card .no { font-size: 16px; word-break: break-all; }
  .meta { line-height: 1.6; }
  .item { align-items: flex-start; }
  .kv { gap: 12px; }
}

/* ===== T-1218 批次4 · 买家售后详情 V4（时间线渐变，仅视觉） ===== */
.no { font-family: var(--font-display); letter-spacing: -.01em; }
.amount b { font-family: var(--font-display); }
.tl-item { position: relative; }
.tl-item:not(:last-child)::before { content: ""; position: absolute; left: 4px; top: 16px; bottom: -14px; width: 2px; background: linear-gradient(180deg, var(--accent-soft), var(--border)); border-radius: 2px; }
.tl-dot { width: 10px; height: 10px; margin-top: 4px; position: relative; z-index: 1; }
.tl-dot.on { background: var(--grad-sunset); box-shadow: 0 0 0 4px var(--accent-soft), 0 2px 8px rgba(227, 93, 47, .35); }
.tl-remark { background: linear-gradient(165deg, #fbf6ee, #f7f0e4); border: 1px solid var(--border); }
.side { background: linear-gradient(165deg, #fffdfa, #fbf6ee); }
.total .price { font-family: var(--font-display); }
.side-btn.el-button--primary { background: var(--grad-sunset); border-color: transparent; color: #fff; box-shadow: var(--glow); }
</style>
