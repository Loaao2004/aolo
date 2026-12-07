<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  activateCoupon,
  COUPON_STATUS,
  couponTone,
  createCoupon,
  disableCoupon,
  listCoupons,
  updateCoupon,
  type Coupon,
  type CouponPayload,
} from '@/api/coupons'
import { formatDateTime, formatMoney } from '@/utils/format'

type StatusFilter = 'ALL' | 'DRAFT' | 'ACTIVE' | 'DISABLED'

const loading = ref(false)
const rows = ref<Coupon[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const statusFilter = ref<StatusFilter>('ALL')

const counts = computed(() => ({
  all: total.value,
  draft: rows.value.filter((r) => r.status === 'DRAFT').length,
  active: rows.value.filter((r) => r.status === 'ACTIVE').length,
  disabled: rows.value.filter((r) => r.status === 'DISABLED').length,
}))

const summary = computed(() => ({
  claimed: rows.value.reduce((s, r) => s + (r.claimedQuantity || 0), 0),
  used: rows.value.reduce((s, r) => s + (r.usedCount || 0), 0),
  discount: rows.value.reduce((s, r) => s + Number(r.discountTotal || 0), 0),
}))

const dialog = reactive({
  open: false,
  mode: 'create' as 'create' | 'edit',
  saving: false,
  couponNo: '',
  form: {
    name: '',
    thresholdAmount: 300,
    discountAmount: 30,
    totalQuantity: 100,
    perMemberLimit: 1,
    range: [] as string[],
    description: '',
  },
})

function resetForm() {
  dialog.form = {
    name: '',
    thresholdAmount: 300,
    discountAmount: 30,
    totalQuantity: 100,
    perMemberLimit: 1,
    range: [],
    description: '',
  }
}

async function load() {
  loading.value = true
  try {
    const res = await listCoupons({
      status: statusFilter.value === 'ALL' ? undefined : statusFilter.value,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    })
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function applyStatus(value: StatusFilter) {
  statusFilter.value = value
  pageNum.value = 1
  load()
}

function openCreate() {
  dialog.mode = 'create'
  dialog.couponNo = ''
  resetForm()
  dialog.open = true
}

function openEdit(row: Coupon) {
  dialog.mode = 'edit'
  dialog.couponNo = row.couponNo
  dialog.form = {
    name: row.name,
    thresholdAmount: Number(row.thresholdAmount),
    discountAmount: Number(row.discountAmount),
    totalQuantity: row.totalQuantity,
    perMemberLimit: row.perMemberLimit || 1,
    range: [row.startTime, row.endTime],
    description: row.description || '',
  }
  dialog.open = true
}

async function save() {
  if (!dialog.form.name.trim()) {
    ElMessage.warning('请填写券名称')
    return
  }
  if (dialog.form.discountAmount >= dialog.form.thresholdAmount) {
    ElMessage.warning('优惠金额必须小于使用门槛')
    return
  }
  if (!dialog.form.range?.length) {
    ElMessage.warning('请选择有效期')
    return
  }
  dialog.saving = true
  try {
    const payload: CouponPayload = {
      name: dialog.form.name.trim(),
      thresholdAmount: Number(dialog.form.thresholdAmount),
      discountAmount: Number(dialog.form.discountAmount),
      totalQuantity: Number(dialog.form.totalQuantity),
      perMemberLimit: Number(dialog.form.perMemberLimit),
      startTime: dialog.form.range[0],
      endTime: dialog.form.range[1],
      description: dialog.form.description.trim() || undefined,
    }
    if (dialog.mode === 'create') {
      const res = await createCoupon(payload)
      ElMessage.success(`已创建草稿 ${res.couponNo}`)
    } else {
      await updateCoupon(dialog.couponNo, payload)
      ElMessage.success('已保存')
    }
    dialog.open = false
    await load()
  } finally {
    dialog.saving = false
  }
}

async function toggle(row: Coupon) {
  const activate = row.status !== 'ACTIVE'
  const action = activate ? '启用' : '停用'
  await ElMessageBox.confirm(
    activate
      ? `启用后买家即可领取「${row.name}」，确认启用？`
      : `停用后买家将无法继续领取「${row.name}」，已领取的仍可使用，确认停用？`,
    `${action}优惠券`,
    { confirmButtonText: `确认${action}`, cancelButtonText: '取消', type: 'warning' },
  )
  if (activate) await activateCoupon(row.couponNo)
  else await disableCoupon(row.couponNo)
  ElMessage.success(`已${action}`)
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="eyebrow">COUPONS</div>
        <h1>优惠券</h1>
        <p class="page-sub">平台券的创建、发放与效果统计。启用后买家可在领券中心领取，结算时抵扣。</p>
      </div>
      <el-button type="primary" @click="openCreate">新建优惠券</el-button>
    </div>

    <div class="stats">
      <div class="stat">
        <span class="stat-label">已领取</span>
        <div class="stat-value">{{ summary.claimed }}<small> 张</small></div>
        <p class="stat-foot">当前页优惠券累计领取</p>
      </div>
      <div class="stat">
        <span class="stat-label">已使用</span>
        <div class="stat-value">{{ summary.used }}<small> 张</small></div>
        <p class="stat-foot">核销后的订单抵扣次数</p>
      </div>
      <div class="stat">
        <span class="stat-label">优惠总额</span>
        <div class="stat-value">{{ formatMoney(summary.discount) }}</div>
        <p class="stat-foot">当前页已核销优惠金额</p>
      </div>
    </div>

    <div class="chip-row">
      <button class="f-chip" :class="{ 'is-active': statusFilter === 'ALL' }" @click="applyStatus('ALL')">
        全部 <span class="n">{{ counts.all }}</span>
      </button>
      <button class="f-chip" :class="{ 'is-active': statusFilter === 'DRAFT' }" @click="applyStatus('DRAFT')">
        草稿 <span class="n">{{ counts.draft }}</span>
      </button>
      <button class="f-chip" :class="{ 'is-active': statusFilter === 'ACTIVE' }" @click="applyStatus('ACTIVE')">
        进行中 <span class="n">{{ counts.active }}</span>
      </button>
      <button class="f-chip" :class="{ 'is-active': statusFilter === 'DISABLED' }" @click="applyStatus('DISABLED')">
        已停用 <span class="n">{{ counts.disabled }}</span>
      </button>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" row-key="couponNo" @row-click="openEdit">
        <el-table-column label="优惠券" min-width="230">
          <template #default="{ row }">
            <div class="coupon-name">{{ row.name }}</div>
            <div class="coupon-no mono">{{ row.couponNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="优惠" width="160">
          <template #default="{ row }">
            <span class="discount">减 {{ formatMoney(row.discountAmount) }}</span>
            <span class="muted"> · 满 {{ formatMoney(row.thresholdAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="库存 / 已领" width="130">
          <template #default="{ row }">
            <span class="mono">{{ row.claimedQuantity }} / {{ row.totalQuantity }}</span>
          </template>
        </el-table-column>
        <el-table-column label="已用" width="80">
          <template #default="{ row }">
            <span class="mono">{{ row.usedCount ?? 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="优惠总额" width="110">
          <template #default="{ row }">
            <span class="mono">{{ formatMoney(row.discountTotal ?? 0) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="有效期" min-width="200">
          <template #default="{ row }">
            <div class="time">{{ formatDateTime(row.startTime) }}</div>
            <div class="time muted">至 {{ formatDateTime(row.endTime) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-pill" :class="couponTone(row.status)">
              {{ COUPON_STATUS[row.status] || row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <button class="link" @click.stop="toggle(row)">
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </button>
            <button v-if="row.status === 'DRAFT'" class="link" @click.stop="openEdit(row)">编辑</button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <span class="muted">共 {{ total }} 张</span>
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          @current-change="load"
          @size-change="load"
        />
      </div>
    </div>

    <el-dialog
      v-model="dialog.open"
      :title="dialog.mode === 'create' ? '新建优惠券' : '编辑优惠券'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form label-position="top">
        <el-form-item label="券名称" required>
          <el-input v-model="dialog.form.name" maxlength="30" show-word-limit placeholder="例如：满 300 减 30" />
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="使用门槛（元）" required>
            <el-input-number v-model="dialog.form.thresholdAmount" :min="0.01" :precision="2" :step="10" />
          </el-form-item>
          <el-form-item label="优惠金额（元）" required>
            <el-input-number v-model="dialog.form.discountAmount" :min="0.01" :precision="2" :step="5" />
          </el-form-item>
          <el-form-item label="发行总量" required>
            <el-input-number v-model="dialog.form.totalQuantity" :min="1" :step="10" />
          </el-form-item>
          <el-form-item label="每人限领" required>
            <el-input-number v-model="dialog.form.perMemberLimit" :min="1" :max="10" />
          </el-form-item>
        </div>
        <el-form-item label="有效期" required>
          <el-date-picker
            v-model="dialog.form.range"
            type="datetimerange"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="使用说明">
          <el-input v-model="dialog.form.description" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; }
.stats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; margin: 18px 0 14px; }
.stat { border: 1px solid var(--border); border-radius: 10px; background: var(--surface); padding: 14px 16px; }
.stat-label { font-size: 12px; color: var(--muted); }
.stat-value { margin-top: 6px; font-size: 24px; font-weight: 600; color: var(--fg); }
.stat-value small { font-size: 12px; font-weight: 400; color: var(--muted); }
.stat-foot { margin: 6px 0 0; font-size: 12px; color: var(--meta); }
.chip-row { display: flex; gap: 8px; margin-bottom: 12px; }
.table-card { margin-top: 0; }
.coupon-name { font-weight: 600; color: var(--fg); }
.coupon-no { margin-top: 3px; font-size: 11.5px; color: var(--meta); }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; }
.discount { color: var(--accent); font-weight: 600; }
.muted { color: var(--meta); font-size: 12px; }
.time { font-size: 12.5px; }
.link { border: 0; background: none; color: var(--accent); cursor: pointer; padding: 0 8px 0 0; font-size: 13px; }
.link:hover { text-decoration: underline; }
.pager { display: flex; align-items: center; justify-content: space-between; padding: 12px 16px; border-top: 1px solid var(--border); }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
</style>
