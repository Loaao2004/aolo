import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import BasicLayout from '@/layouts/BasicLayout.vue'
import { useAuthStore } from '@/stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    public?: boolean
    permission?: string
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
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/dashboard/DashboardView.vue'),
        meta: { title: '数据看板', permission: 'platform:dashboard:view' },
      },
      {
        path: 'merchants',
        name: 'merchant-list',
        component: () => import('@/views/merchant/MerchantListView.vue'),
        meta: { title: '商家审核', permission: 'platform:merchant:view' },
      },
      {
        path: 'product-audits',
        name: 'product-audit-list',
        component: () => import('@/views/product/ProductAuditListView.vue'),
        meta: { title: '商品审核', permission: 'platform:product:audit' },
      },
      {
        path: 'categories',
        name: 'categories',
        component: () => import('@/views/category/CategoryView.vue'),
        meta: { title: '分类管理', permission: 'platform:category:manage' },
      },
      {
        path: 'merchant-accounts',
        name: 'merchant-accounts',
        component: () => import('@/views/account/MerchantAccountsView.vue'),
        meta: { title: '商家账号', permission: 'platform:merchant-account:manage' },
      },
      {
        path: 'orders',
        name: 'platform-orders',
        component: () => import('@/views/order/PlatformOrdersView.vue'),
        meta: { title: '订单监管', permission: 'platform:order:view' },
      },
      {
        path: 'after-sales',
        name: 'platform-after-sales',
        component: () => import('@/views/after-sales/AfterSaleListView.vue'),
        meta: { title: '售后监管', permission: 'platform:after-sale:view' },
      },
      {
        path: 'settlements',
        name: 'platform-settlements',
        component: () => import('@/views/finance/SettlementListView.vue'),
        meta: { title: '结算管理', permission: 'platform:settlement:view' },
      },
      {
        path: 'withdrawals',
        name: 'platform-withdrawals',
        component: () => import('@/views/finance/WithdrawalListView.vue'),
        meta: { title: '提现审核', permission: 'platform:withdrawal:view' },
      },
      {
        path: 'coupons',
        name: 'coupons',
        component: () => import('@/views/coupons/CouponListView.vue'),
        meta: { title: '优惠券', permission: 'platform:coupon:manage' },
      },
      {
        path: 'banners',
        name: 'banners',
        component: () => import('@/views/banners/BannerListView.vue'),
        meta: { title: '首页 Banner', permission: 'platform:banner:manage' },
      },
      {
        path: 'seckill',
        name: 'seckill',
        component: () => import('@/views/seckill/SeckillListView.vue'),
        meta: { title: '限时秒杀', permission: 'platform:seckill:manage' },
      },
      {
        path: 'commissions',
        name: 'commissions',
        component: () => import('@/views/commission/CommissionView.vue'),
        meta: { title: '佣金管理', permission: 'platform:commission:view' },
      },
      {
        path: 'platform-accounts',
        name: 'platform-accounts',
        component: () => import('@/views/rbac/PlatformAccountsView.vue'),
        meta: { title: '平台账号', permission: 'platform:account:manage' },
      },
      {
        path: 'roles',
        name: 'roles',
        component: () => import('@/views/rbac/RolesView.vue'),
        meta: { title: '角色权限', permission: 'platform:role:manage' },
      },
      {
        path: 'audit-logs',
        name: 'audit-logs',
        component: () => import('@/views/rbac/AuditLogsView.vue'),
        meta: { title: '审计日志', permission: 'platform:audit:view' },
      },
      {
        path: 'audit-history',
        name: 'audit-history',
        component: () => import('@/views/governance/AuditHistoryView.vue'),
        meta: { title: '审核历史', permission: 'platform:audit-history:view' },
      },
      {
        path: 'penalties',
        name: 'penalties',
        component: () => import('@/views/governance/PenaltyListView.vue'),
        meta: { title: '违规处罚', permission: 'platform:penalty:manage' },
      },
      {
        path: 'ops',
        name: 'ops-monitor',
        component: () => import('@/views/ops/OpsMonitorView.vue'),
        meta: { title: '运维监管', permission: 'platform:ops:view' },
      },
      {
        path: 'agent/overview',
        name: 'agent-overview',
        component: () => import('@/views/agent/AgentOverviewView.vue'),
        meta: { title: '智能客服·运行总览', permission: 'platform:agent:overview:view' },
      },
      {
        path: 'agent/providers',
        name: 'agent-providers',
        component: () => import('@/views/agent/AgentProvidersView.vue'),
        meta: { title: '智能客服·模型接入', permission: 'platform:agent:provider:manage' },
      },
      {
        path: 'agent/knowledge',
        name: 'agent-knowledge',
        component: () => import('@/views/agent/AgentKnowledgeView.vue'),
        meta: { title: '智能客服·知识库', permission: 'platform:agent:kb:view' },
      },
      {
        path: 'agent/conversations',
        name: 'agent-conversations',
        component: () => import('@/views/agent/AgentConversationsView.vue'),
        meta: { title: '智能客服·会话记录', permission: 'platform:agent:conversation:view' },
      },
      {
        path: 'profile',
        name: 'profile',
        component: () => import('@/views/profile/ProfileView.vue'),
        meta: { title: '个人中心' },
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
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
  if (!auth.ready) {
    try {
      await auth.ensureAccess()
    } catch {
      await auth.logout()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }
  if (to.meta.permission && !auth.has(to.meta.permission)) {
    ElMessage.warning('当前角色没有访问该页面的权限')
    return auth.menus[0]?.path || '/profile'
  }
  return true
})

export default router
