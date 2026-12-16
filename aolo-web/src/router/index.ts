import { createRouter, createWebHistory } from 'vue-router'
import ShopLayout from '@/layouts/ShopLayout.vue'
import { getToken } from '@/utils/token'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: ShopLayout,
      children: [
        { path: '', name: 'home', component: () => import('@/views/home/HomeView.vue') },
        { path: 'products', name: 'products', component: () => import('@/views/product/ProductListView.vue') },
        { path: 'products/:id', name: 'product-detail', component: () => import('@/views/product/ProductDetailView.vue') },
        {
          path: 'seckill',
          name: 'seckill',
          component: () => import('@/views/seckill/SeckillView.vue'),
          meta: { title: '限时秒杀' },
        },
        { path: 'stores/:id', name: 'store', component: () => import('@/views/store/StoreView.vue') },
        {
          path: 'cart',
          name: 'cart',
          component: () => import('@/views/cart/CartView.vue'),
          meta: { requiresAuth: true },
        },
        {
          path: 'checkout',
          name: 'checkout',
          component: () => import('@/views/checkout/CheckoutView.vue'),
          meta: { requiresAuth: true },
        },
        {
          path: 'orders',
          name: 'orders',
          component: () => import('@/views/order/OrderListView.vue'),
          meta: { requiresAuth: true },
        },
        {
          path: 'orders/:orderNo',
          name: 'order-detail',
          component: () => import('@/views/order/OrderDetailView.vue'),
          meta: { requiresAuth: true },
        },
    {
      path: 'coupons',
      name: 'coupons',
      component: () => import('@/views/coupon/CouponCenterView.vue'),
      meta: { title: '优惠券', requiresAuth: true, activeMenu: '/coupons' },
    },
        {
          path: 'notifications',
          name: 'notifications',
          component: () => import('@/views/notification/NotificationsView.vue'),
          meta: { title: '通知中心', requiresAuth: true },
        },
        {
          path: 'after-sales',
          name: 'after-sales',
          component: () => import('@/views/after-sales/AfterSaleListView.vue'),
          meta: { requiresAuth: true },
        },
        {
          path: 'reviews',
          name: 'reviews',
          component: () => import('@/views/review/MyReviewsView.vue'),
          meta: { title: '我的评价', requiresAuth: true },
        },
        {
          path: 'favorites',
          name: 'favorites',
          component: () => import('@/views/favorite/FavoritesView.vue'),
          meta: { title: '我的收藏', requiresAuth: true },
        },
        {
          path: 'after-sales/:afterSaleNo',
          name: 'after-sale-detail',
          component: () => import('@/views/after-sales/AfterSaleDetailView.vue'),
          meta: { requiresAuth: true },
        },
        {
          path: 'pay/result',
          name: 'pay-result',
          component: () => import('@/views/payment/PaymentResultView.vue'),
          meta: { requiresAuth: true },
        },
        {
          path: 'pay/:orderNo',
          name: 'pay',
          component: () => import('@/views/payment/PaymentView.vue'),
          meta: { requiresAuth: true },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('@/views/member/ProfileView.vue'),
          meta: { requiresAuth: true },
        },
        {
          path: 'addresses',
          name: 'addresses',
          component: () => import('@/views/member/AddressView.vue'),
          meta: { requiresAuth: true },
        },
      ],
    },
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/auth/LoginView.vue'),
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('@/views/auth/RegisterView.vue'),
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach((to) => {
  if (to.meta.requiresAuth && !getToken()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  return true
})

export default router
