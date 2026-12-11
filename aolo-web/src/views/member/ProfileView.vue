<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import Icon from '@/components/Icon.vue'
import { changePassword, getProfile, listAddresses, listOrders, updateProfile, uploadAvatar } from '@/api/member'
import { listAfterSales } from '@/api/after-sales'
import { listMyCoupons } from '@/api/coupons'
import { listFavorites } from '@/api/reviews'
import { useAuthStore } from '@/stores/auth'
import { formatDateTime, formatMoney, ORDER_STATUS, statusTone } from '@/utils/format'
import type { Address, Order } from '@/api/types'
import type { MemberCoupon } from '@/api/coupons'
import type { FavoriteItem } from '@/api/reviews'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(true)
const saving = ref(false)
const editVisible = ref(false)
const pwdVisible = ref(false)
const uploading = ref(false)
const avatarInput = ref<HTMLInputElement | null>(null)
const form = ref({ nickname: '', phone: '', avatar: '' })
const pwd = ref({ oldPassword: '', newPassword: '', confirm: '' })
const pwdLoading = ref(false)
const addresses = ref<Address[]>([])
const coupons = ref<MemberCoupon[]>([])
const favorites = ref<FavoriteItem[]>([])
const recentOrders = ref<Order[]>([])
const counts = ref({ UNPAID: 0, PAID: 0, COMPLETED: 0, AFTER_SALES: 0, COUPONS: 0, FAVORITES: 0 })

const benefits = [
  { icon: 'shield-check', title: '正品保障', desc: '平台审核 · 假一赔十' },
  { icon: 'refresh-ccw', title: '7 天无理由', desc: '签收起 7 天内可退' },
  { icon: 'truck', title: '满 99 包邮', desc: '大部分商品包邮到家' },
  { icon: 'message-circle', title: '专属客服', desc: '售前售后一对一' },
]

const displayName = computed(() => auth.user?.nickname || auth.user?.username || '买家')
const initial = computed(() => displayName.value.slice(0, 1))
const defaultAddress = computed(() => addresses.value.find((a) => a.isDefault) || addresses.value[0])
const membersSince = computed(() =>
  auth.user?.createTime ? formatDateTime(auth.user.createTime).slice(0, 10) : '—',
)
const maskedPhone = computed(() => {
  const phone = auth.user?.phone || ''
  return phone ? phone.replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2') : '未绑定'
})
const fullAddress = (a: Address) => `${a.province}${a.city}${a.district} ${a.detailAddress}`

const statCards = computed(() => [
  { label: '待支付', value: counts.value.UNPAID, icon: 'credit-card', to: '/orders?status=UNPAID', tone: 'warn' },
  { label: '待发货', value: counts.value.PAID, icon: 'package', to: '/orders?status=PAID', tone: 'info' },
  { label: '已完成', value: counts.value.COMPLETED, icon: 'check', to: '/orders?status=COMPLETED', tone: 'ok' },
  { label: '退款/售后', value: counts.value.AFTER_SALES, icon: 'refresh-ccw', to: '/after-sales', tone: 'danger' },
])

interface QuickLink {
  label: string
  icon: string
  hint: string
  to?: string
  action?: 'password'
}

const quickLinks = computed<QuickLink[]>(() => [
  { label: '优惠券', icon: 'ticket', hint: `${counts.value.COUPONS} 张可用`, to: '/coupons' },
  { label: '我的收藏', icon: 'heart', hint: `${counts.value.FAVORITES} 件好物`, to: '/favorites' },
  { label: '收货地址', icon: 'map-pin', hint: `${addresses.value.length} 个地址`, to: '/addresses' },
  { label: '退款/售后', icon: 'refresh-ccw', hint: '进度与记录', to: '/after-sales' },
  { label: '全部订单', icon: 'package', hint: '历史订单', to: '/orders' },
  { label: '账号安全', icon: 'shield-check', hint: '修改密码', action: 'password' },
])

function onQuick(item: QuickLink) {
  if (item.action === 'password') {
    pwdVisible.value = true
    return
  }
  if (item.to) router.push(item.to)
}

async function load() {
  loading.value = true
  try {
    const [me, list] = await Promise.all([getProfile(), listAddresses()])
    auth.user = me
    addresses.value = list
    form.value = { nickname: me.nickname || '', phone: me.phone || '', avatar: me.avatar || '' }
  } finally {
    loading.value = false
  }
  loadCounts()
  loadExtras()
}

async function loadCounts() {
  const safe = async (p: Promise<{ total: number }>) => {
    try {
      return (await p).total
    } catch {
      return 0
    }
  }
  const [unpaid, paid, completed, afterSales] = await Promise.all([
    safe(listOrders({ status: 'UNPAID', pageNum: 1, pageSize: 1 })),
    safe(listOrders({ status: 'PAID', pageNum: 1, pageSize: 1 })),
    safe(listOrders({ status: 'COMPLETED', pageNum: 1, pageSize: 1 })),
    safe(listAfterSales({ pageNum: 1, pageSize: 1 }) as Promise<{ total: number }>),
  ])
  counts.value = { ...counts.value, UNPAID: unpaid, PAID: paid, COMPLETED: completed, AFTER_SALES: afterSales }
}

async function loadExtras() {
  const [couponList, favoriteList, orderPage] = await Promise.all([
    listMyCoupons('UNUSED').catch(() => []),
    listFavorites().catch(() => []),
    listOrders({ pageNum: 1, pageSize: 2 }).catch(() => ({ pageNum: 1, pageSize: 2, total: 0, list: [] as Order[] })),
  ])
  coupons.value = Array.isArray(couponList) ? couponList : []
  favorites.value = Array.isArray(favoriteList) ? favoriteList : []
  recentOrders.value = Array.isArray(orderPage?.list) ? orderPage.list : []
  counts.value = {
    ...counts.value,
    COUPONS: coupons.value.length,
    FAVORITES: favorites.value.length,
  }
}

const couponPreview = computed(() => coupons.value.slice(0, 2))
const favoritePreview = computed(() => favorites.value.slice(0, 6))
const recentPreview = computed(() => recentOrders.value.slice(0, 2))

async function save() {
  saving.value = true
  try {
    await updateProfile({
      nickname: form.value.nickname.trim() || undefined,
      phone: form.value.phone.trim() || undefined,
      avatar: form.value.avatar.trim() || undefined,
    })
    // 后端 PUT /member/profile 返回 data:null，需重新拉取资料
    auth.user = await getProfile()
    editVisible.value = false
    ElMessage.success('资料已保存')
  } finally {
    saving.value = false
  }
}

function pickAvatar() {
  avatarInput.value?.click()
}

async function onAvatarChange(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    ElMessage.warning('仅支持 jpg、png、webp 图片')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.warning('图片不能超过 5MB')
    return
  }
  uploading.value = true
  try {
    const res = await uploadAvatar(file)
    form.value.avatar = res.url
    ElMessage.success('头像已上传，保存后生效')
  } catch {
    /* 拦截器已提示 */
  } finally {
    uploading.value = false
  }
}

function openPassword() {
  pwd.value = { oldPassword: '', newPassword: '', confirm: '' }
  pwdVisible.value = true
}

async function submitPassword() {
  if (!pwd.value.oldPassword || !pwd.value.newPassword) {
    ElMessage.warning('请填写完整')
    return
  }
  if (pwd.value.newPassword.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  if (pwd.value.newPassword !== pwd.value.confirm) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  pwdLoading.value = true
  try {
    await changePassword(pwd.value.oldPassword, pwd.value.newPassword)
    ElMessage.success('密码已修改，请重新登录')
    await auth.logout()
    router.push('/login')
  } finally {
    pwdLoading.value = false
  }
}

async function onLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录才能查看订单与购物车。', '退出登录', {
      confirmButtonText: '退出登录',
      cancelButtonText: '再想想',
      type: 'warning',
    })
  } catch {
    return
  }
  await auth.logout()
  ElMessage.success('已退出登录')
  router.replace('/login')
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page profile-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <span class="sep">/</span>
      <span class="current">个人中心</span>
    </nav>

    <header class="page-head">
      <div>
        <p class="eyebrow">MY ACCOUNT</p>
        <h1 class="page-title">个人中心</h1>
        <p class="page-sub">账号资料、订单状态与常用入口，都收在这一页。</p>
      </div>
    </header>

    <div class="profile-grid">
      <div class="profile-main">
        <section class="card block profile-hero">
          <div class="hero-glow" aria-hidden="true"></div>
          <span class="avatar">
            <img v-if="auth.user?.avatar" :src="auth.user.avatar" alt="头像" />
            <template v-else>{{ initial }}</template>
          </span>
          <div class="identity">
            <div class="name-row">
              <h2 class="name">{{ displayName }}</h2>
              <span class="member-chip"><Icon name="badge-check" :size="12" /> 平台会员</span>
            </div>
            <p class="meta">{{ auth.user?.username }}<template v-if="auth.user?.phone"> · {{ maskedPhone }}</template></p>
            <p class="meta since">会员自 {{ membersSince }}</p>
          </div>
          <div class="hero-side">
            <div class="mini-stats">
              <button type="button" @click="router.push('/coupons')">
                <b>{{ counts.COUPONS }}</b><span>可用券</span>
              </button>
              <button type="button" @click="router.push('/favorites')">
                <b>{{ counts.FAVORITES }}</b><span>收藏</span>
              </button>
              <button type="button" @click="router.push('/addresses')">
                <b>{{ addresses.length }}</b><span>地址</span>
              </button>
            </div>
            <el-button class="edit-btn" @click="editVisible = true"><Icon name="user" :size="14" /> 编辑资料</el-button>
          </div>
        </section>

        <section class="card block benefits">
          <div v-for="b in benefits" :key="b.title" class="benefit">
            <span class="benefit-icon"><Icon :name="b.icon" :size="16" /></span>
            <div class="benefit-body"><b>{{ b.title }}</b><span>{{ b.desc }}</span></div>
          </div>
        </section>

        <section class="card block">
          <div class="block-head">
            <span>订单状态</span>
            <router-link to="/orders" class="more">全部订单 →</router-link>
          </div>
          <div class="stats-grid">
            <router-link v-for="s in statCards" :key="s.label" :to="s.to" class="stat-card">
              <span class="stat-icon" :class="`tone-${s.tone}`"><Icon :name="s.icon" :size="16" /></span>
              <span class="stat-num">{{ s.value }}</span>
              <span class="stat-label">{{ s.label }}</span>
            </router-link>
          </div>
        </section>

        <section class="card block">
          <div class="block-head">
            <span>最近订单</span>
            <router-link to="/orders" class="more">全部订单 →</router-link>
          </div>
          <div v-if="recentPreview.length" class="order-list">
            <router-link
              v-for="o in recentPreview"
              :key="o.id"
              :to="`/orders/${o.orderNo}`"
              class="order-row"
            >
              <div class="order-main">
                <b>{{ o.orderNo }}</b>
                <span>{{ formatDateTime(o.createTime) }}</span>
              </div>
              <span class="pill" :class="`tone-${statusTone(o.status)}`">{{ ORDER_STATUS[o.status] || o.status }}</span>
              <b class="order-amount">{{ formatMoney(o.payAmount) }}</b>
            </router-link>
          </div>
          <div v-else class="empty-row">还没有订单，<router-link to="/products" class="link">去逛逛 →</router-link></div>
        </section>

        <section class="card block">
          <div class="block-head">
            <span>常用入口</span>
          </div>
          <div class="quick-grid">
            <button v-for="q in quickLinks" :key="q.label" type="button" class="quick-item" @click="onQuick(q)">
              <span class="quick-icon"><Icon :name="q.icon" :size="17" /></span>
              <span class="quick-body">
                <b>{{ q.label }}</b>
                <span>{{ q.hint }}</span>
              </span>
              <Icon name="chevron-right" :size="14" class="quick-arrow" />
            </button>
          </div>
        </section>

        <section class="card block">
          <div class="block-head">
            <span>可用优惠券</span>
            <router-link to="/coupons" class="more">领券中心 →</router-link>
          </div>
          <div v-if="couponPreview.length" class="coupon-list">
            <div v-for="c in couponPreview" :key="c.memberCouponId" class="coupon-row">
              <span class="coupon-amount"><i>¥</i>{{ c.discountAmount }}</span>
              <div class="coupon-body">
                <b>{{ c.name }}</b>
                <span>满 {{ c.thresholdAmount }} 可用<template v-if="c.endTime"> · {{ c.endTime.slice(0, 10) }} 到期</template></span>
              </div>
              <router-link to="/coupons" class="coupon-go">去使用</router-link>
            </div>
          </div>
          <div v-else class="empty-row">暂无可用券，<router-link to="/coupons" class="link">去领券 →</router-link></div>
        </section>

        <section class="card block">
          <div class="block-head">
            <span>我的收藏</span>
            <router-link to="/favorites" class="more">全部收藏 →</router-link>
          </div>
          <div v-if="favoritePreview.length" class="fav-grid">
            <router-link
              v-for="f in favoritePreview"
              :key="f.productId"
              :to="`/products/${f.productId}`"
              class="fav-item"
            >
              <img :src="f.mainImage || '/logo.svg'" :alt="f.productName" loading="lazy" />
              <span>{{ f.productName }}</span>
            </router-link>
          </div>
          <div v-else class="empty-row">还没有收藏，<router-link to="/products" class="link">去逛逛 →</router-link></div>
        </section>

        <section class="card block">
          <div class="block-head">
            <span>收货地址</span>
            <router-link to="/addresses" class="more">管理地址 →</router-link>
          </div>
          <div v-if="defaultAddress" class="addr">
            <span class="addr-icon"><Icon name="map-pin" :size="16" /></span>
            <div class="addr-body">
              <div class="addr-top">
                <b>{{ defaultAddress.receiverName }}</b>
                <span class="muted">{{ defaultAddress.receiverPhone }}</span>
                <span v-if="defaultAddress.isDefault" class="tag">默认</span>
              </div>
              <p class="addr-line">{{ fullAddress(defaultAddress) }}</p>
            </div>
            <span class="addr-count">共 {{ addresses.length }} 个地址</span>
          </div>
          <div v-else class="empty-row">
            还没有收货地址，<router-link to="/addresses" class="link">去添加 →</router-link>
          </div>
        </section>
      </div>

      <aside class="profile-side">
        <section class="card block">
          <div class="block-head"><span>账号资料</span></div>
          <dl class="kv">
            <div><dt>用户名</dt><dd>{{ auth.user?.username || '—' }}</dd></div>
            <div><dt>昵称</dt><dd>{{ auth.user?.nickname || '—' }}</dd></div>
            <div><dt>手机号</dt><dd>{{ maskedPhone }}</dd></div>
            <div><dt>注册时间</dt><dd>{{ membersSince }}</dd></div>
          </dl>
        </section>

        <section class="card block">
          <div class="block-head"><span>账号安全</span></div>
          <div class="security">
            <div class="sec-row">
              <span class="sec-icon"><Icon name="shield-check" :size="15" /></span>
              <div class="sec-body">
                <b>登录密码</b>
                <span>已设置 · 建议定期更换</span>
              </div>
              <button type="button" class="sec-action" @click="openPassword">修改</button>
            </div>
            <div class="sec-row">
              <span class="sec-icon"><Icon name="smartphone" :size="15" /></span>
              <div class="sec-body">
                <b>手机号</b>
                <span>{{ maskedPhone }}</span>
              </div>
              <button type="button" class="sec-action" @click="editVisible = true">
                {{ auth.user?.phone ? '更换' : '绑定' }}
              </button>
            </div>
            <div class="sec-row">
              <span class="sec-icon"><Icon name="badge-check" :size="15" /></span>
              <div class="sec-body">
                <b>账号状态</b>
                <span>正常使用中</span>
              </div>
              <span class="sec-ok">正常</span>
            </div>
          </div>
        </section>

        <button type="button" class="logout-btn" @click="onLogout"><Icon name="log-out" :size="15" /> 退出登录</button>
      </aside>
    </div>

    <el-dialog v-model="editVisible" title="编辑资料" width="min(420px, 92vw)">
      <div class="avatar-editor">
        <span class="avatar avatar-preview">
          <img v-if="form.avatar" :src="form.avatar" alt="头像预览" />
          <template v-else>{{ initial }}</template>
        </span>
        <div class="avatar-actions">
          <div class="avatar-btns">
            <el-button size="small" :loading="uploading" @click="pickAvatar">上传头像</el-button>
            <button v-if="form.avatar" type="button" class="avatar-remove" @click="form.avatar = ''">移除</button>
          </div>
          <p class="avatar-hint">支持 jpg / png / webp，不超过 5MB</p>
        </div>
        <input ref="avatarInput" type="file" accept="image/jpeg,image/png,image/webp" hidden @change="onAvatarChange" />
      </div>
      <el-form label-position="top">
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" placeholder="给自己起个名字" maxlength="20" show-word-limit />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="11 位手机号" maxlength="11" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存资料</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="pwdVisible" title="修改密码" width="min(420px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="当前密码">
          <el-input v-model="pwd.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="pwd.newPassword" type="password" show-password placeholder="至少 6 位" />
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input v-model="pwd.confirm" type="password" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdLoading" @click="submitPassword">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.block { padding: 20px 22px; }
.block-head { display: flex; align-items: center; justify-content: space-between; font-size: 14px; font-weight: 700; margin-bottom: 6px; }
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.crumbs .sep { color: var(--border-strong); }
.page-head { padding: 14px 0 22px; }
.eyebrow { font: 700 10.5px/1 var(--font-mono, monospace); letter-spacing: 0.22em; color: var(--accent-deep); margin: 0 0 10px; }
.page-title { font-size: clamp(26px, 3.2vw, 36px); font-weight: 800; letter-spacing: -0.02em; margin: 0 0 6px; }
.page-sub { color: var(--muted); font-size: 13px; margin: 0; }

.profile-grid { display: grid; grid-template-columns: minmax(0, 2fr) minmax(280px, 1fr); gap: 20px; align-items: start; }
.profile-main { display: flex; flex-direction: column; gap: 20px; }
.profile-side { display: flex; flex-direction: column; gap: 20px; position: sticky; top: 88px; }

/* 身份卡：暖橙渐变 + 数据概览 */
.profile-hero {
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 26px;
  background:
    radial-gradient(120% 140% at 0% 0%, #fff7f1 0%, #ffe9dc 52%, #f8ddcd 100%);
  border: 1px solid rgba(227, 93, 47, 0.16);
}
.hero-glow {
  position: absolute;
  right: -60px;
  top: -70px;
  width: 220px;
  height: 220px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(227, 93, 47, 0.18), transparent 68%);
  pointer-events: none;
}
.profile-hero::after {
  content: '';
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(227, 93, 47, 0.14) 1px, transparent 1px);
  background-size: 18px 18px;
  opacity: 0.35;
  pointer-events: none;
  mask-image: linear-gradient(115deg, transparent 42%, #000 100%);
}
.avatar img { width: 100%; height: 100%; object-fit: cover; border-radius: 50%; }
.avatar-editor { display: flex; align-items: center; gap: 16px; padding: 4px 0 18px; }
.avatar-preview { width: 64px; height: 64px; font-size: 24px; flex-shrink: 0; }
.avatar-actions { display: flex; flex-direction: column; gap: 6px; }
.avatar-btns { display: flex; align-items: center; gap: 12px; }
.avatar-remove { border: none; background: none; color: var(--muted); font-size: 12px; cursor: pointer; padding: 0; }
.avatar-remove:hover { color: var(--accent); }
.avatar-hint { margin: 0; font-size: 11.5px; color: var(--muted); }
.avatar {
  position: relative;
  z-index: 1;
  width: 72px;
  height: 72px;
  border-radius: 50%;
  background: linear-gradient(140deg, #fff, #ffe4d6);
  color: var(--accent-deep);
  display: grid;
  place-items: center;
  font-size: 26px;
  font-weight: 800;
  flex-shrink: 0;
  box-shadow: 0 0 0 4px rgba(255, 255, 255, 0.75), 0 10px 24px rgba(190, 93, 51, 0.18);
}
.identity { position: relative; z-index: 1; min-width: 0; flex: 1; }
.name-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.name { font-size: 21px; font-weight: 800; margin: 0; letter-spacing: -0.01em; }
.member-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 9px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.72);
  border: 1px solid rgba(227, 93, 47, 0.22);
  color: var(--accent-deep);
  font-size: 11px;
  font-weight: 700;
}
.meta { color: #7a6459; font-size: 12.5px; margin: 0; }
.meta.since { margin-top: 4px; color: #9c8378; }
.hero-side { position: relative; z-index: 1; display: flex; flex-direction: column; align-items: flex-end; gap: 10px; }
.mini-stats { display: flex; gap: 8px; }
.mini-stats button {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  min-width: 62px;
  padding: 8px 10px;
  border-radius: 12px;
  border: 1px solid rgba(255, 255, 255, 0.9);
  background: rgba(255, 255, 255, 0.6);
  cursor: pointer;
  transition: transform 0.15s ease, background 0.15s ease;
}
.mini-stats button:hover { transform: translateY(-1px); background: #fff; }
.mini-stats b { font-size: 17px; font-weight: 800; color: var(--ink); line-height: 1; }
.mini-stats span { font-size: 11px; color: #8b7266; }
.edit-btn { display: inline-flex; align-items: center; gap: 6px; }

.more { color: var(--muted); font-size: 12.5px; }
.more:hover { color: var(--accent); }

/* 订单状态 */
.stats-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; padding: 16px 0 2px; }
.stat-card {
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  padding: 14px 12px;
  background: var(--surface);
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  transition: border-color 0.15s ease, transform 0.15s ease, box-shadow 0.15s ease;
}
.stat-card:hover { border-color: var(--accent-line); transform: translateY(-2px); box-shadow: var(--shadow-sm); }
.stat-icon { width: 32px; height: 32px; border-radius: 10px; display: grid; place-items: center; margin-bottom: 5px; }
.tone-warn { background: var(--accent-soft); color: var(--accent-deep); }
.tone-info { background: #eaf2fd; color: #3569a8; }
.tone-ok { background: #e9f5ec; color: #2f7d46; }
.tone-danger { background: #fdeceb; color: #b94a3f; }
.stat-num { font-size: 23px; font-weight: 800; color: var(--ink); line-height: 1; }
.stat-label { font-size: 12px; color: var(--muted); }

/* 常用入口宫格 */
.quick-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; padding: 14px 0 2px; }
.quick-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  background: var(--surface);
  cursor: pointer;
  text-align: left;
  transition: border-color 0.15s ease, transform 0.15s ease, background 0.15s ease;
}
.quick-item:hover { border-color: var(--accent-line); background: #fffaf6; transform: translateY(-1px); }
.quick-icon {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: var(--accent-soft);
  color: var(--accent-deep);
}
.quick-body { min-width: 0; flex: 1; display: flex; flex-direction: column; gap: 2px; }
.quick-body b { font-size: 13px; color: var(--ink); font-weight: 700; }
.quick-body span { font-size: 11.5px; color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.quick-arrow { color: var(--muted-2); flex-shrink: 0; }

/* 收货地址 */
.addr { display: flex; align-items: flex-start; gap: 12px; padding: 14px 0 2px; }
.addr-icon {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: var(--accent-soft);
  color: var(--accent-deep);
  margin-top: 2px;
}
.addr-body { flex: 1; min-width: 0; }
.addr-top { display: flex; align-items: center; gap: 10px; }
.addr-top b { font-size: 14px; }
.muted { color: var(--muted); font-size: 12.5px; }
.tag { background: var(--accent-soft); color: var(--accent-deep); border-radius: 5px; font-size: 11px; padding: 1px 7px; }
.addr-line { margin: 8px 0 0; color: var(--ink-2); font-size: 13.5px; }
.addr-count { flex-shrink: 0; font-size: 12px; color: var(--muted); align-self: center; }
.empty-row { padding: 18px 0 10px; color: var(--muted); font-size: 13px; }
.link { color: var(--accent); font-weight: 600; }

/* 账号资料 */
.kv { margin: 6px 0 0; padding: 4px 0 0; }
.kv div { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; padding: 8px 0; border-bottom: 1px dashed var(--border); }
.kv div:last-child { border-bottom: none; }
.kv dt { color: var(--muted); font-size: 12px; }
.kv dd { margin: 0; font-size: 13px; color: var(--ink); max-width: 65%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

/* 账号安全 */
.security { display: flex; flex-direction: column; padding-top: 4px; }
.sec-row { display: flex; align-items: center; gap: 10px; padding: 11px 0; border-bottom: 1px dashed var(--border); }
.sec-row:last-child { border-bottom: none; }
.sec-icon {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 9px;
  display: grid;
  place-items: center;
  background: var(--accent-soft);
  color: var(--accent-deep);
}
.sec-body { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.sec-body b { font-size: 13px; color: var(--ink); }
.sec-body span { font-size: 11.5px; color: var(--muted); }
.sec-action { border: 0; background: none; color: var(--accent); font-size: 12.5px; font-weight: 600; cursor: pointer; padding: 4px 2px; }
.sec-action:hover { color: var(--accent-hover, var(--accent-deep)); }
.sec-ok { font-size: 11.5px; color: #2f7d46; background: #e9f5ec; border-radius: 5px; padding: 2px 8px; font-weight: 600; }

/* 会员权益条 */
.benefits { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.benefit { display: flex; align-items: center; gap: 9px; }
.benefit-icon {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: var(--accent-soft);
  color: var(--accent-deep);
}
.benefit-body { min-width: 0; display: flex; flex-direction: column; gap: 1px; }
.benefit-body b { font-size: 12.5px; color: var(--ink); font-weight: 700; white-space: nowrap; }
.benefit-body span { font-size: 11px; color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

/* 最近订单 */
.order-list { display: flex; flex-direction: column; padding-top: 4px; }
.order-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px dashed var(--border);
}
.order-row:last-child { border-bottom: none; }
.order-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.order-main b { font-size: 12.5px; color: var(--ink); font-weight: 600; font-variant-numeric: tabular-nums; }
.order-main span { font-size: 11.5px; color: var(--muted); }
.order-amount { font-size: 13px; font-weight: 700; color: var(--ink); white-space: nowrap; }
.pill { font-size: 11px; padding: 2px 8px; border-radius: 999px; white-space: nowrap; font-weight: 600; }
.pill.tone-orange { background: var(--accent-soft); color: var(--accent-deep); }
.pill.tone-green { background: #e9f5ec; color: #2f7d46; }
.pill.tone-red { background: #fdeceb; color: #b94a3f; }
.pill.tone-blue { background: #eaf2fd; color: #3569a8; }
.pill.tone-gray { background: var(--surface-warm, #f4efe9); color: var(--muted); }

/* 优惠券 */
.coupon-list { display: flex; flex-direction: column; gap: 8px; padding: 10px 0 2px; }
.coupon-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border: 1px dashed rgba(227, 93, 47, 0.3);
  border-radius: var(--radius-md);
  background: linear-gradient(120deg, #fff9f4, #fffdfb);
}
.coupon-amount { font-size: 19px; font-weight: 800; color: var(--accent-deep); min-width: 58px; }
.coupon-amount i { font-style: normal; font-size: 12px; margin-right: 1px; }
.coupon-body { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.coupon-body b { font-size: 12.5px; color: var(--ink); }
.coupon-body span { font-size: 11.5px; color: var(--muted); }
.coupon-go { font-size: 12px; font-weight: 600; color: var(--accent); white-space: nowrap; }
.coupon-go:hover { color: var(--accent-deep); }

/* 收藏预览 */
.fav-grid { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 10px; padding: 12px 0 2px; }
.fav-item { display: flex; flex-direction: column; gap: 6px; min-width: 0; }
.fav-item img {
  width: 100%;
  aspect-ratio: 1;
  object-fit: cover;
  border-radius: 10px;
  border: 1px solid var(--border);
  background: var(--surface-warm, #f4efe9);
  transition: transform 0.15s ease, border-color 0.15s ease;
}
.fav-item:hover img { transform: translateY(-2px); border-color: var(--accent-line); }
.fav-item span { font-size: 11.5px; color: var(--ink-2); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.logout-btn { display: inline-flex; align-items: center; justify-content: center; gap: 7px; width: 100%; border: 1px solid var(--red-line, #f0c4c0); color: #b94a3f; background: var(--surface); border-radius: var(--radius-md); padding: 12px; font-size: 13px; font-weight: 600; cursor: pointer; }
.logout-btn:hover { background: #fdf1ef; }
.logout-btn svg { width: 15px; height: 15px; }

@media (max-width: 1023px) {
  .profile-grid { grid-template-columns: minmax(0, 1fr); }
  .profile-side { position: static; }
}
@media (max-width: 720px) {
  .profile-hero { padding: 18px; gap: 14px; flex-wrap: wrap; }
  .avatar { width: 56px; height: 56px; font-size: 21px; }
  .hero-side { width: 100%; flex-direction: row; align-items: center; justify-content: space-between; }
  .stats-grid { grid-template-columns: repeat(2, 1fr); }
  .quick-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .benefits { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .fav-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .edit-btn { padding: 6px 10px; font-size: 12px; }
}
</style>
