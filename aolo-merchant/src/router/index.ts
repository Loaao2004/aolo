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
        { path: 'orders', name: 'orders', component: () => import('@/views/common/PlaceholderView.vue'), meta: { title: '订单管理', task: 'T-1204-03' } },
        { path: 'commissions', name: 'commissions', component: () => import('@/views/common/PlaceholderView.vue'), meta: { title: '佣金记录', task: 'T-1204-03' } },
        { path: 'accounts', name: 'accounts', component: () => import('@/views/common/PlaceholderView.vue'), meta: { title: '子账号', task: 'P2' } },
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
