import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore, type MenuNode } from '@/stores/auth'
import AdminLayout from '@/layout/AdminLayout.vue'

const viewModules = import.meta.glob('../views/**/*.vue')

const staticRoutes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/',
    name: 'Root',
    component: AdminLayout,
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '数据看板' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes: staticRoutes
})

function registerDynamicRoutes(menus: MenuNode[]) {
  const flat = (nodes: MenuNode[]): MenuNode[] =>
    nodes.flatMap((n) => [n, ...(n.children ? flat(n.children) : [])])

  for (const m of flat(menus)) {
    if (m.menuType !== 'MENU' || !m.path || !m.component) continue
    if (m.path === '/dashboard') continue
    const key = `../views/${m.component.replace(/^\//, '')}.vue`
    const loader = viewModules[key]
    if (!loader) continue
    const routeName = `Dyn_${m.id}`
    if (!router.hasRoute(routeName)) {
      router.addRoute('Root', {
        path: m.path.replace(/^\//, ''),
        name: routeName,
        component: loader,
        meta: { title: m.menuName, perms: m.perms }
      })
    }
  }
}

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.path === '/login') {
    if (auth.isLoggedIn) return '/dashboard'
    return true
  }
  if (!auth.isLoggedIn) {
    return `/login?redirect=${encodeURIComponent(to.fullPath)}`
  }
  if (!auth.routesLoaded) {
    try {
      const menus = await auth.loadMenus()
      registerDynamicRoutes(menus)
      return { ...to, replace: true }
    } catch {
      auth.logout()
      return '/login'
    }
  }
  return true
})

export default router
