<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import Icon from '@/components/Icon.vue'
import { checkCartAll, getCart, removeCartItem, removeInvalidCartItems, updateCartItem } from '@/api/member'
import { useCartStore } from '@/stores/cart'
import { formatMoney, specEntries } from '@/utils/format'
import type { Cart, CartItem, CartStore } from '@/api/types'

const router = useRouter()
const cartStore = useCartStore()
const cart = ref<Cart | null>(null)
const loading = ref(true)
const busy = ref(false)

const invalidItems = computed<CartItem[]>(() => {
  if (!cart.value) return []
  return cart.value.stores.flatMap((store) => store.items.filter((item) => item.invalid))
})

const validStores = computed<CartStore[]>(() => {
  if (!cart.value) return []
  return cart.value.stores.filter((store) => store.items.some((item) => !item.invalid))
})

const checkedCount = computed(() => (cart.value ? cart.value.checkedQuantity : 0))
const checkedAmount = computed(() => (cart.value ? cart.value.checkedAmount : 0))
const canCheckout = computed(() => checkedCount.value > 0)

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    cart.value = await getCart()
  } finally {
    if (!silent) loading.value = false
    cartStore.refresh()
  }
}

async function toggleItem(item: CartItem, checked: boolean | string | number) {
  if (busy.value) return
  busy.value = true
  try {
    await updateCartItem(item.id, { checked: Boolean(checked) })
    await load(true)
  } finally {
    busy.value = false
  }
}

async function toggleStore(store: CartStore, checked: boolean | string | number) {
  const targets = store.items.filter((item) => !item.invalid)
  const value = Boolean(checked)
  if (targets.every((item) => item.checked === value)) return
  busy.value = true
  try {
    for (const item of targets) {
      if (item.checked !== value) await updateCartItem(item.id, { checked: value })
    }
    await load(true)
  } finally {
    busy.value = false
  }
}

async function toggleAll(checked: boolean | string | number) {
  busy.value = true
  try {
    await checkCartAll(Boolean(checked))
    await load(true)
  } finally {
    busy.value = false
  }
}

async function changeQuantity(item: CartItem, value: number | undefined) {
  const quantity = Number(value || 1)
  if (quantity === item.quantity) return
  busy.value = true
  try {
    await updateCartItem(item.id, { quantity })
    await load(true)
  } finally {
    busy.value = false
  }
}

async function removeItem(item: CartItem) {
  await ElMessageBox.confirm(`确定从购物车移除「${item.productName}」？`, '移除商品', { type: 'warning' })
  await removeCartItem(item.id)
  ElMessage.success('已移除')
  await load(true)
}

async function clearInvalid() {
  const res = await removeInvalidCartItems()
  ElMessage.success(`已清理 ${res?.removed ?? 0} 件失效商品`)
  await load(true)
}

function checkout() {
  if (!canCheckout.value) return
  router.push('/checkout')
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page cart-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <span class="sep">/</span>
      <span class="current">购物车</span>
    </nav>
    <header class="page-head">
      <div>
        <h1 class="page-title">购物车</h1>
        <p class="page-sub">共 {{ cart?.totalQuantity || 0 }} 件商品，勾选后一起结算。</p>
      </div>
    </header>

    <template v-if="cart && validStores.length">
      <div class="cart-layout">
        <div class="cart-main">
          <div class="store-block card" v-for="store in validStores" :key="store.storeId">
            <div class="store-head">
              <el-checkbox :model-value="store.allChecked" @change="(v: boolean | string | number) => toggleStore(store, v)">{{ store.storeName }}</el-checkbox>
              <span class="meta">店铺合计 {{ formatMoney(store.checkedAmount) }}</span>
            </div>

            <div v-for="item in store.items" :key="item.id" class="cart-row" :class="{ invalid: item.invalid }">
              <el-checkbox :model-value="item.checked" :disabled="item.invalid" @change="(v: boolean | string | number) => toggleItem(item, v)" />
              <router-link :to="`/products/${item.productId}`" class="thumb">
                <img :src="item.mainImage || '/logo.svg'" :alt="item.productName" />
              </router-link>
              <div class="row-main">
                <router-link :to="`/products/${item.productId}`" class="row-name">{{ item.productName }}</router-link>
                <div class="row-spec">
                  <span v-for="[key, value] in specEntries(item.specJson, item.specText)" :key="key" class="spec-tag">{{ key }}：{{ value }}</span>
                </div>
                <div v-if="item.invalid" class="invalid-tip">{{ item.invalidReason || '商品已失效' }}</div>
              </div>
              <el-input-number
                :model-value="item.quantity"
                :min="1"
                :max="Math.max(1, item.availableStock)"
                size="small"
                :disabled="item.invalid"
                @change="(v: number | undefined) => changeQuantity(item, v)"
              />
              <div class="row-subtotal price">{{ formatMoney(item.subtotal) }}</div>
              <el-button text type="danger" @click="removeItem(item)">移除</el-button>
            </div>
          </div>

          <div v-if="invalidItems.length" class="invalid-block card">
            <div class="invalid-head">
              <span>失效商品 {{ invalidItems.length }} 件</span>
              <el-button text type="danger" @click="clearInvalid">清空失效商品</el-button>
            </div>
            <div v-for="item in invalidItems" :key="item.id" class="invalid-row">
              <span class="pill gray">失效</span>
              <span class="name">{{ item.productName }}</span>
              <span class="meta">{{ item.invalidReason }}</span>
            </div>
          </div>
        </div>

        <aside class="cart-side card">
          <div class="side-title">结算</div>
          <div class="side-line"><span>已选商品</span><strong>{{ checkedCount }} 件</strong></div>
          <div class="side-line"><span>商品总额</span><strong class="price">{{ formatMoney(checkedAmount) }}</strong></div>
          <div class="side-line"><span>运费</span><strong class="meta">结算时按店铺计算</strong></div>
          <div class="side-total"><span>合计</span><span class="price">{{ formatMoney(checkedAmount) }}</span></div>
          <el-button type="primary" size="large" class="checkout-btn" :disabled="!canCheckout" @click="checkout">
            去结算
          </el-button>
          <el-checkbox class="all-check" :model-value="cart.allChecked" @change="(v: boolean | string | number) => toggleAll(v)">全选购物车</el-checkbox>
        </aside>
      </div>
    </template>

    <div v-else-if="!loading" class="empty-box">
      <div class="big"><Icon name="bag" :size="36" /></div>
      <div>购物车还是空的</div>
      <el-button type="primary" class="empty-btn" @click="router.push('/products')">去逛逛</el-button>
    </div>
  </div>
</template>

<style scoped>
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.crumbs .sep { color: var(--border-strong); }
.page-head { padding: 14px 0 22px; }
.page-title { font-family: var(--font-display); font-size: var(--fs-page); font-weight: 700; letter-spacing: -0.012em; line-height: 1.25; margin: 0 0 6px; }
.page-sub { color: var(--muted); font-size: 13px; margin: 0; }
.cart-layout { display: grid; grid-template-columns: 1fr 300px; gap: 20px; align-items: start; }
.cart-main { display: flex; flex-direction: column; gap: 16px; }
.store-block { padding: 6px 18px 12px; }
.store-head { display: flex; justify-content: space-between; align-items: center; padding: 12px 0; border-bottom: 1px solid var(--border); }
.cart-row { display: grid; grid-template-columns: 24px 76px 1fr 130px 110px 60px; gap: 14px; align-items: center; padding: 16px 0; border-bottom: 1px dashed var(--border); }
.cart-row:last-child { border-bottom: none; }
.cart-row.invalid { opacity: 0.6; }
.thumb { width: 76px; height: 76px; border-radius: 10px; overflow: hidden; background: var(--surface-2); }
.thumb img { width: 100%; height: 100%; object-fit: cover; }
.row-name { font-size: 14px; font-weight: 600; line-height: 1.5; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.row-spec { display: flex; gap: 6px; margin-top: 6px; flex-wrap: wrap; }
.spec-tag { font-size: 11px; color: var(--muted); background: var(--surface-2); border: 1px solid var(--border); border-radius: 6px; padding: 2px 6px; }
.invalid-tip { margin-top: 6px; font-size: 12px; color: var(--accent-dark); }
.row-price { font-size: 14px; }
.row-subtotal { font-size: 15px; }
.cart-side { padding: 22px; position: sticky; top: 88px; }
.side-title { font-size: 16px; font-weight: 800; margin-bottom: 14px; }
.side-line { display: flex; justify-content: space-between; font-size: 13px; color: var(--muted); padding: 7px 0; }
.side-line strong { color: var(--fg); }
.side-total { display: flex; justify-content: space-between; align-items: baseline; border-top: 1px solid var(--border); margin-top: 8px; padding-top: 14px; font-size: 13px; color: var(--muted); }
.side-total .price { font-size: 26px; }
.checkout-btn { width: 100%; margin-top: 16px; }
.all-check { margin-top: 10px; }
.invalid-block { padding: 14px 18px; }
.invalid-head { display: flex; justify-content: space-between; align-items: center; font-size: 13px; color: var(--muted); }
.invalid-row { display: flex; align-items: center; gap: 12px; padding: 8px 0; border-top: 1px dashed var(--border); font-size: 13px; }
.invalid-row .name { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.empty-btn { margin-top: 16px; }
@media (max-width: 1000px) {
  .cart-layout { grid-template-columns: 1fr; }
  .cart-row { grid-template-columns: 24px 64px 1fr 90px; }
  .row-subtotal, .row-price { display: none; }
}
@media (max-width: 720px) {
  .cart-row {
    grid-template-columns: 24px 64px minmax(0, 1fr);
    grid-template-areas: "chk thumb main" "act act act";
    row-gap: 10px;
  }
  .cart-row :deep(.el-checkbox) { grid-area: chk; }
  .cart-row .thumb { grid-area: thumb; }
  .cart-row .row-main { grid-area: main; }
  .cart-row :deep(.el-input-number) { grid-area: act; justify-self: start; width: 112px; }
  .cart-row :deep(.el-button) { grid-area: act; justify-self: end; }
}

/* ---------- T-1218 V4：墨色结算侧栏 + 暖行 ---------- */
.cart-side { background: var(--grad-ink); border-color: transparent; color: #f5efe6; box-shadow: var(--shadow-md); }
.side-title { color: #fff; font-family: var(--font-display); }
.side-line { color: #cfc6ba; }
.side-line strong { color: #fff; }
.side-line strong.price { color: var(--coral); }
.side-total { color: #cfc6ba; border-top-color: rgba(255, 255, 255, .18); }
.side-total .price { color: #fff; font-family: var(--font-display); }
.cart-side :deep(.el-checkbox__label) { color: #cfc6ba; }
.thumb { border-radius: 14px; }
.cart-row { transition: background .15s var(--ease); }
.cart-row:hover { background: rgba(227, 93, 47, .04); }
@media (prefers-reduced-motion: reduce) { .cart-row { transition: none; } }
</style>
