import { createRouter, createWebHistory } from 'vue-router'
import MerchantLayout from '@/layouts/MerchantLayout.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('@/views/login/LoginView.vue'), meta: { public: true, title: '商家登录' } },
    { path: '/apply', name: 'apply', component: () => import('@/views/apply/ApplyView.vue'), meta: { public: true, title: '商家入驻' } },
    {
      path: '/',
      component: MerchantLayout,
      children: [
        { path: '', name: 'home', component: () => import('@/views/home/HomeView.vue'), meta: { title: '概览' } },
        { path: 'store', name: 'store', component: () => import('@/views/store/StoreView.vue'), meta: { title: '店铺设置' } },
        { path: 'products', name: 'products', component: () => import('@/views/products/ProductListView.vue'), meta: { title: '商品管理' } },
        { path: 'products/new', name: 'product-new', component: () => import('@/views/products/ProductEditView.vue'), meta: { title: '发布商品', activeMenu: 'products' } },
        { path: 'products/:id/edit', name: 'product-edit', component: () => import('@/views/products/ProductEditView.vue'), meta: { title: '编辑商品', activeMenu: 'products' } },
        { path: 'orders', name: 'orders', component: () => import('@/views/orders/OrderListView.vue'), meta: { title: '订单管理' } },
        { path: 'after-sales', name: 'after-sales', component: () => import('@/views/after-sales/AfterSaleListView.vue'), meta: { title: '售后管理' } },
        { path: 'reviews', name: 'reviews', component: () => import('@/views/reviews/ReviewListView.vue'), meta: { title: '评价管理' } },
        { path: 'finance', name: 'finance', component: () => import('@/views/finance/FinanceOverviewView.vue'), meta: { title: '资金总览' } },
        { path: 'finance/settlements', name: 'finance-settlements', component: () => import('@/views/finance/SettlementListView.vue'), meta: { title: '结算单' } },
        { path: 'finance/withdrawals', name: 'finance-withdrawals', component: () => import('@/views/finance/WithdrawalListView.vue'), meta: { title: '提现管理' } },
        { path: 'finance/commissions', name: 'finance-commissions', component: () => import('@/views/commissions/CommissionListView.vue'), meta: { title: '佣金明细' } },
        { path: 'finance/logs', name: 'finance-logs', component: () => import('@/views/finance/FinanceLogsView.vue'), meta: { title: '资金流水' } },
        { path: 'commissions', redirect: '/finance/commissions' },
        { path: 'accounts', name: 'accounts', component: () => import('@/views/accounts/SubAccountsView.vue'), meta: { title: '子账号', activeMenu: 'accounts' } },
        { path: 'penalties', name: 'penalties', component: () => import('@/views/penalties/PenaltiesView.vue'), meta: { title: '处罚记录' } },
        { path: 'notifications', name: 'notifications', component: () => import('@/views/notifications/NotificationsView.vue'), meta: { title: '通知中心' } },
        { path: 'profile', name: 'profile', component: () => import('@/views/profile/ProfileView.vue'), meta: { title: '个人中心' } },
      ],
    },
  ],
})

router.beforeEach((to) => {
  const token = localStorage.getItem('aolo-merchant-token')
  if (!to.meta.public && !token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.public && token && to.name !== 'apply') {
    return { path: '/' }
  }
  return true
})

export default router
