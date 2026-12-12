import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior(to, _from, savedPosition) {
    if (savedPosition) return savedPosition
    if (to.hash) return { el: to.hash, behavior: 'smooth' }
    return { top: 0 }
  },
  routes: [
    {
      path: '/',
      name: 'home',
      component: () => import('../views/HomeView.vue'),
    },
    {
      path: '/items/:id(\\d+)',
      name: 'item-detail',
      component: () => import('../views/ItemDetailView.vue'),
    },
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
      meta: { guestOnly: true },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('../views/RegisterView.vue'),
      meta: { guestOnly: true },
    },
    {
      path: '/reports/new',
      name: 'report-create',
      component: () => import('../views/ReportCreateView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/reports/:id(\\d+)/edit',
      name: 'report-edit',
      component: () => import('../views/ReportEditView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/me/profile',
      name: 'profile',
      component: () => import('../views/ProfileView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/me',
      redirect: { name: 'my-reports' },
    },
    {
      path: '/me/reports',
      name: 'my-reports',
      component: () => import('../views/MyReportsView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/me/matches',
      name: 'my-matches',
      component: () => import('../views/MyMatchesView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/me/claims',
      name: 'my-claims',
      component: () => import('../views/MyClaimsView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/me/handovers',
      name: 'my-handovers',
      component: () => import('../views/MyHandoversView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/me/notifications',
      name: 'notifications',
      component: () => import('../views/NotificationsView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/admin',
      redirect: { name: 'admin-moderation' },
    },
    {
      path: '/admin/analytics',
      name: 'admin-analytics',
      component: () => import('../views/AdminAnalyticsView.vue'),
      meta: { requiresAuth: true, requiresAdmin: true },
    },
    {
      path: '/admin/moderation',
      name: 'admin-moderation',
      component: () => import('../views/AdminModerationView.vue'),
      meta: { requiresAuth: true, requiresStaff: true },
    },
    {
      path: '/admin/claims',
      name: 'admin-claims',
      component: () => import('../views/AdminClaimsView.vue'),
      meta: { requiresAuth: true, requiresStaff: true },
    },
    {
      path: '/admin/matches',
      name: 'admin-matches',
      component: () => import('../views/AdminMatchesView.vue'),
      meta: { requiresAuth: true, requiresStaff: true },
    },
    {
      path: '/admin/handovers',
      name: 'admin-handovers',
      component: () => import('../views/AdminHandoversView.vue'),
      meta: { requiresAuth: true, requiresStaff: true },
    },
    {
      path: '/admin/safekeeping',
      name: 'admin-safekeeping',
      component: () => import('../views/AdminSafekeepingView.vue'),
      meta: { requiresAuth: true, requiresStaff: true },
    },
    {
      path: '/admin/accounts',
      name: 'admin-accounts',
      component: () => import('../views/AdminAccountsView.vue'),
      meta: { requiresAuth: true, requiresAdmin: true },
    },
    {
      path: '/admin/reference',
      name: 'admin-reference',
      component: () => import('../views/AdminReferenceView.vue'),
      meta: { requiresAuth: true, requiresAdmin: true },
    },
    {
      path: '/admin/audit',
      name: 'admin-audit',
      component: () => import('../views/AdminAuditView.vue'),
      meta: { requiresAuth: true, requiresAdmin: true },
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('../views/NotFoundView.vue'),
    },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  await auth.bootstrap()
  if (to.meta.requiresAuth && !auth.isAuthenticated) {
    return { name: 'login', query: { next: to.fullPath } }
  }
  if (to.meta.requiresAdmin && !auth.isAdmin) {
    return { name: 'home' }
  }
  if (to.meta.requiresStaff && !auth.isStaffOrAdmin) {
    return { name: 'home' }
  }
  if (to.meta.guestOnly && auth.isAuthenticated) {
    return { name: 'home' }
  }
  return true
})

export default router
