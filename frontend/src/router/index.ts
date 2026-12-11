import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import type { PermissionVO } from '../api/auth'
import { ApiError } from '../api/http'
import { useUserStore } from '../stores/user'
import { getToken } from '../utils/auth-token'
import { buildMenuRoutes } from './dynamic'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    breadcrumb?: string[]
    affix?: boolean
    dark?: boolean
    public?: boolean
    requiresAdmin?: boolean
    permission?: string
    icon?: string
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    name: 'admin',
    component: () => import('../layouts/AdminLayout.vue'),
    children: [
      {
        path: '',
        name: 'home',
        component: () => import('../views/HomeView.vue'),
        meta: { title: '首页', affix: true },
      },
      {
        path: 'profile',
        name: 'profile',
        component: () => import('../views/ProfileView.vue'),
        meta: { title: '个人中心', breadcrumb: ['个人中心'] },
      },
      {
        path: '403',
        name: 'forbidden',
        component: () => import('../views/Error403.vue'),
        meta: { title: '没有访问权限' },
      },
    ],
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/LoginView.vue'),
    meta: { dark: true, public: true },
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('../views/RegisterView.vue'),
    meta: { dark: true, public: true },
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('../views/NotFoundView.vue'),
  },
]

/**
 * 菜单尚未配置时使用的静态兜底路由，
 * 保证管理员仍可进入用户/角色/权限管理完成初始化。
 */
const fallbackRoutes: RouteRecordRaw[] = [
  {
    path: 'system/user',
    name: 'system-user',
    component: () => import('../views/system/UserView.vue'),
    meta: {
      title: '用户管理',
      breadcrumb: ['系统管理', '用户管理'],
      icon: 'User',
      requiresAdmin: true,
    },
  },
  {
    path: 'system/role',
    name: 'system-role',
    component: () => import('../views/system/RoleView.vue'),
    meta: {
      title: '角色管理',
      breadcrumb: ['系统管理', '角色管理'],
      icon: 'UserFilled',
      requiresAdmin: true,
    },
  },
  {
    path: 'system/permission',
    name: 'system-permission',
    component: () => import('../views/system/PermissionView.vue'),
    meta: {
      title: '权限管理',
      breadcrumb: ['系统管理', '权限管理'],
      icon: 'Key',
      requiresAdmin: true,
    },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

let appliedRouteNames: string[] = []

function resetAppliedRoutes() {
  for (const name of appliedRouteNames) {
    if (router.hasRoute(name)) {
      router.removeRoute(name)
    }
  }
  appliedRouteNames = []
}

/** 菜单为空时挂载静态兜底路由，否则按后端菜单动态注册 */
function applyMenuRoutes(menus: PermissionVO[]) {
  resetAppliedRoutes()

  const dynamicRoutes = menus.length ? buildMenuRoutes(menus) : []
  const normalize = (path: string) => (path.startsWith('/') ? path : `/${path}`)
  const dynamicPaths = new Set(dynamicRoutes.map(route => normalize(route.path)))

  // 兜底路由始终保留：管理员可继续进入未配置菜单的管理页，普通用户由 requiresAdmin 拦截
  const records = [
    ...dynamicRoutes,
    ...fallbackRoutes.filter(route => !dynamicPaths.has(normalize(route.path))),
  ]

  for (const record of records) {
    router.addRoute('admin', record)
    if (record.name) {
      appliedRouteNames.push(String(record.name))
    }
  }
}

// 登录/注册页使用暗色主题，后台页面使用亮色主题
router.afterEach((to) => {
  document.documentElement.classList.toggle('dark', to.meta.dark === true)
})

// 路由守卫：登录校验 -> 首次进入拉取权限/菜单 -> 页面权限校验
router.beforeEach(async (to) => {
  const userStore = useUserStore()

  if (to.meta.public) {
    return true
  }

  if (!getToken()) {
    if (userStore.token || userStore.user) {
      userStore.clear()
    }
    return { path: '/login', query: { redirect: to.fullPath }, replace: true }
  }

  // 刷新页面后权限与菜单不做持久化，每次进入后台都重新拉取
  if (!userStore.accessLoaded) {
    try {
      await userStore.loadAccess()
      applyMenuRoutes(userStore.menus)
    } catch (error) {
      if (!(error instanceof ApiError && error.status === 401)) {
        ElMessage.error(error instanceof Error ? error.message : '加载权限失败，请重新登录')
      }
      userStore.clear()
      return { path: '/login', query: { redirect: to.fullPath }, replace: true }
    }
    // 动态路由注册完成后重新匹配当前地址
    return { path: to.path, query: to.query, hash: to.hash, replace: true }
  }

  if (to.meta.requiresAdmin && !userStore.isAdmin) {
    return { path: '/403', replace: true }
  }

  if (to.meta.permission && !userStore.hasPermission(to.meta.permission)) {
    return { path: '/403', replace: true }
  }

  // 未匹配到路由且是系统管理路径，按无权限处理，避免普通用户直接访问
  if (to.name === 'not-found' && to.path.startsWith('/system')) {
    return { path: '/403', replace: true }
  }

  return true
})

export default router
