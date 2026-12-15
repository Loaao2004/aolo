<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import MIcon from '@/components/MIcon.vue'
import { applyWithdrawal } from '@/api/finance'
import { useAuthStore } from '@/stores/auth'
import { formatMoney } from '@/utils/format'

const props = withDefaults(defineProps<{ modelValue: boolean; available: number; preset?: 'all' | '' }>(), {
  preset: '',
})
const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'submitted'): void
}>()

const auth = useAuthStore()
const saving = ref(false)
const error = ref('')
const form = reactive({ amount: '', accountName: '', bankName: '', accountNo: '' })

function reset() {
  error.value = ''
  form.amount = props.preset === 'all' && props.available >= 1 ? props.available.toFixed(2) : ''
  form.accountName = auth.store?.storeName || ''
  form.bankName = ''
  form.accountNo = ''
}

watch(
  () => props.modelValue,
  (v) => { if (v) reset() },
)

function close() {
  if (saving.value) return
  emit('update:modelValue', false)
}

function fillAll() {
  if (props.available < 1) {
    ElMessage.warning('可提现金额不足 ¥1.00，暂不可提现')
    return
  }
  form.amount = props.available.toFixed(2)
  error.value = ''
}

function validate(): string {
  const raw = String(form.amount).trim()
  if (!raw) return '请输入提现金额'
  if (!/^\d+(\.\d{1,2})?$/.test(raw)) return '提现金额最多两位小数，且需为大于 0 的数字'
  const amount = Number(raw)
  if (!(amount >= 1)) return '单笔提现金额不得低于 ¥1.00'
  if (amount > props.available + 1e-9) return `提现金额不能超过可提现余额 ${formatMoney(props.available)}`
  if (!form.accountName.trim()) return '请填写开户名'
  if (!form.bankName.trim()) return '请填写开户银行'
  if (!/^\d{8,32}$/.test(form.accountNo.replace(/\s/g, ''))) return '收款账号需为 8–32 位数字'
  return ''
}

async function submit() {
  error.value = validate()
  if (error.value) return
  saving.value = true
  try {
    await applyWithdrawal({
      amount: Number(Number(form.amount).toFixed(2)),
      accountName: form.accountName.trim(),
      bankName: form.bankName.trim(),
      accountNo: form.accountNo.replace(/\s/g, ''),
    })
    ElMessage.success('提现申请已提交，等待平台审核')
    emit('update:modelValue', false)
    emit('submitted')
  } catch {
    /* 业务错误由 request 拦截器提示（如重复申请 409） */
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="申请提现"
    width="min(480px, 94vw)"
    align-center
    :close-on-click-modal="!saving"
    :show-close="!saving"
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <div class="wd-balance">
      <span>可提现余额</span>
      <b class="num">{{ formatMoney(available) }}</b>
    </div>

    <div class="wd-form">
      <label class="field" for="wd-amount">
        <span class="wd-label">提现金额 <em>*</em><span class="wd-hint">单笔 ≥ ¥1.00</span></span>
        <div class="wd-amount">
          <span class="wd-cur">¥</span>
          <input
            id="wd-amount"
            v-model.trim="form.amount"
            class="input"
            type="text"
            inputmode="decimal"
            autocomplete="off"
            placeholder="请输入提现金额"
            @input="error = ''"
          />
          <button class="link-btn" type="button" @click="fillAll">全部提现</button>
        </div>
      </label>
      <p v-if="error" class="wd-error" role="alert"><MIcon name="alert-circle" />{{ error }}</p>

      <div class="wd-section">
        <div class="section-label">收款账户</div>
        <label class="field">
          <span class="wd-label">开户名 <em>*</em></span>
          <input v-model.trim="form.accountName" class="input" type="text" maxlength="40" placeholder="与银行开户名称一致" />
        </label>
        <label class="field">
          <span class="wd-label">开户银行 <em>*</em></span>
          <input v-model.trim="form.bankName" class="input" type="text" maxlength="60" placeholder="如：招商银行深圳科技园支行" />
        </label>
        <label class="field">
          <span class="wd-label">收款账号 <em>*</em></span>
          <input v-model.trim="form.accountNo" class="input" type="text" inputmode="numeric" maxlength="40" autocomplete="off" placeholder="8–32 位银行卡号 / 对公账号" />
        </label>
      </div>

      <ul class="wd-rules">
        <li>提交后进入平台审核，审核通过后由平台打款；驳回时金额自动退回可提现余额。</li>
        <li>同一时间仅可有一笔待审核的提现申请。</li>
      </ul>
    </div>

    <template #footer>
      <button class="btn btn-outline" type="button" :disabled="saving" @click="close">取消</button>
      <button class="btn btn-primary" type="button" :class="{ 'is-loading': saving }" :disabled="saving" @click="submit">
        {{ saving ? '提交中…' : '确认申请' }}
      </button>
    </template>
  </el-dialog>
</template>

<style scoped>
.wd-balance {
  display: flex; align-items: baseline; justify-content: space-between; gap: 12px;
  padding: 12px 14px; margin-bottom: 16px;
  border: 1px solid var(--border); border-radius: var(--radius);
  background: var(--surface-warm);
  font-size: 12px; color: var(--sub);
}
.wd-balance b { font-family: var(--font-display); font-size: 24px; font-weight: 700; color: var(--ink); }
.wd-form { display: flex; flex-direction: column; gap: 14px; }
.wd-label { font-size: 12.5px; font-weight: 500; color: var(--ink-soft); }
.wd-label em, .field > label em { color: var(--danger); font-style: normal; margin-left: 2px; }
.wd-hint { margin-left: auto; font-size: 11px; font-weight: 400; color: var(--muted); }
.field > .wd-label { display: flex; align-items: center; gap: 4px; }
.wd-amount { position: relative; display: flex; align-items: center; gap: 8px; }
.wd-amount .input { padding-left: 28px; font-family: var(--font-display); font-size: 18px; font-weight: 700; height: 44px; }
.wd-cur { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); font-size: 14px; color: var(--sub); pointer-events: none; }
.wd-amount .link-btn { flex: none; font-size: 12px; color: var(--primary); }
.wd-error { display: flex; align-items: center; gap: 5px; margin: -4px 0 0; font-size: 12px; color: var(--danger); }
.wd-error .ic { width: 13px; height: 13px; flex: none; }
.wd-section { display: flex; flex-direction: column; gap: 12px; padding-top: 14px; border-top: 1px solid var(--border); }
.wd-rules { margin: 2px 0 0; padding: 10px 12px 10px 26px; border-radius: var(--radius-sm); background: var(--surface-warm); color: var(--sub); font-size: 11.5px; line-height: 1.8; list-style: disc; }
</style>
