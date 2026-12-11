import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import type { LoginRequest, PermissionVO, UserInfo } from '../api/auth'
import {
  getCurrentUser,
  getMyMenus,
  getMyPermissions,
  login as loginRequest,
  logout as logoutRequest,
} from '../api/auth'
import { clearToken, getToken, saveToken } from '../utils/auth-token'

export const useUserStore = defineStore(
  'user',
  () => {
    const token = ref(getToken())
    const user = ref<UserInfo | null>(null)
    /** 当前用户权限标识，来源 /api/auth/permissions */
    const permissions = ref<string[]>([])
    /** 当前用户菜单树，来源 /api/auth/menus */
    const menus = ref<PermissionVO[]>([])
    /** 权限与菜单是否已从后端加载（刷新后需重新拉取，不做持久化） */
    const accessLoaded = ref(false)

    const nickname = computed(() => user.value?.nickname ?? '未登录')
    const isAdmin = computed(() => (user.value?.roles ?? []).includes('admin'))
    const roleLabel = computed(() => (isAdmin.value ? '管理员' : '普通用户'))

    function setToken(value: string) {
      token.value = value
      saveToken(value)
    }

    function setUser(value: UserInfo) {
      user.value = value
    }

    function clear() {
      token.value = ''
      user.value = null
      permissions.value = []
      menus.value = []
      accessLoaded.value = false
      clearToken()
    }

    /** 判断是否拥有权限标识；传入数组时命中任意一个即可 */
    function hasPermission(code: string | string[]): boolean {
      if (!code || (Array.isArray(code) && code.length === 0)) return true
      const codes = Array.isArray(code) ? code : [code]
      return codes.some(item => permissions.value.includes(item))
    }

    /**
     * 拉取当前用户信息、权限与菜单。
     * 每次刷新页面都会重新请求，保证角色权限变更后即时生效。
     */
    async function loadAccess() {
      const [info, perms, menuTree] = await Promise.all([
        getCurrentUser(),
        getMyPermissions(),
        getMyMenus(),
      ])
      user.value = info
      permissions.value = perms
      menus.value = menuTree
      accessLoaded.value = true
    }

    /** 邮箱密码登录，成功后保存 token 与用户信息 */
    async function login(payload: LoginRequest) {
      const data = await loginRequest(payload)
      if (!data.tokenValue) {
        throw new Error('登录响应异常，请稍后重试')
      }
      setToken(data.tokenValue)
      // 换账号登录时清掉上一个账号的权限与菜单，由路由守卫重新拉取
      permissions.value = []
      menus.value = []
      accessLoaded.value = false
      if (data.user) {
        setUser(data.user)
      }
      return data
    }

    /** 从后端刷新当前登录用户信息 */
    async function fetchCurrentUser() {
      if (!token.value) return null
      const info = await getCurrentUser()
      user.value = info
      return info
    }

    /** 退出登录：无论接口是否成功，都清理本地登录态 */
    async function logout() {
      try {
        await logoutRequest()
      } catch {
        // token 已失效时忽略接口错误
      } finally {
        clear()
      }
    }

    return {
      token,
      user,
      permissions,
      menus,
      accessLoaded,
      nickname,
      isAdmin,
      roleLabel,
      setToken,
      setUser,
      clear,
      hasPermission,
      loadAccess,
      login,
      fetchCurrentUser,
      logout,
    }
  },
  {
    persist: {
      key: 'user-info-store',
      pick: ['user'],
    },
  },
)
