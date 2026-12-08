import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import BasicLayout from '@/layouts/BasicLayout.vue'
import { useAuthStore } from '@/stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    public?: boolean
    activeMenu?: string
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/login/LoginView.vue'),
    meta: { title: '登录', public: true },
  },
  {
    path: '/',
    component: BasicLayout,
    redirect: '/merchants',
    children: [
      {
        path: 'merchants',
        name: 'merchant-list',
        component: () => import('@/views/merchant/MerchantListView.vue'),
        meta: { title: '商家审核' },
      },
      {
        path: 'product-audits',
        name: 'product-audit-list',
        component: () => import('@/views/product/ProductAuditListView.vue'),
        meta: { title: '商品审核' },
      },
      {
        path: 'categories',
        name: 'categories',
        component: () => import('@/views/category/CategoryView.vue'),
        meta: { title: '分类管理' },
      },
      {
        path: 'merchant-accounts',
        name: 'merchant-accounts',
        component: () => import('@/views/account/MerchantAccountsView.vue'),
        meta: { title: '商家账号' },
      },
      {
        path: 'orders',
        name: 'platform-orders',
        component: () => import('@/views/order/PlatformOrdersView.vue'),
        meta: { title: '订单监管' },
      },
      {
        path: 'after-sales',
        name: 'platform-after-sales',
        component: () => import('@/views/after-sales/AfterSaleListView.vue'),
        meta: { title: '售后监管' },
      },
      {
        path: 'banners',
        name: 'banners',
        component: () => import('@/views/banners/BannerListView.vue'),
        meta: { title: '首页 Banner' },
      },
      {
        path: 'seckill',
        name: 'seckill',
        component: () => import('@/views/seckill/SeckillListView.vue'),
        meta: { title: '限时秒杀' },
      },
    {
      path: 'coupons',
      name: 'coupons',
      component: () => import('@/views/coupons/CouponListView.vue'),
      meta: { title: '优惠券' },
    },
      {
        path: 'commissions',
        name: 'commissions',
        component: () => import('@/views/commission/CommissionView.vue'),
        meta: { title: '佣金管理' },
      },
      {
        path: 'profile',
        name: 'profile',
        component: () => import('@/views/profile/ProfileView.vue'),
        meta: { title: '个人中心' },
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/merchants' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach(async (to) => {
  document.title = to.meta.title ? `${to.meta.title} · Aolo 平台管理` : 'Aolo 平台管理'
  if (to.meta.public) return true

  const auth = useAuthStore()
  if (!auth.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!auth.user) {
    try {
      await auth.loadProfile()
    } catch {
      await auth.logout()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }
  return true
})

export default router
