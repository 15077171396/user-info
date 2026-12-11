import { createApp } from 'vue'
import { createPinia } from 'pinia'
import piniaPluginPersistedstate from 'pinia-plugin-persistedstate'
import 'element-plus/theme-chalk/dark/css-vars.css'
import 'virtual:uno.css'
import './style.css'
import App from './App.vue'
import router from './router'
import { setUnauthorizedHandler } from './api/http'
import { permission } from './directives/permission'
import { useUserStore } from './stores/user'

const pinia = createPinia()
pinia.use(piniaPluginPersistedstate)

const app = createApp(App).use(pinia).use(router)

app.directive('permission', permission)

let handlingUnauthorized = false

// 401 统一处理：清理登录态并跳转登录页，避免 http 层直接依赖 Pinia / Router
setUnauthorizedHandler(() => {
  if (handlingUnauthorized) return
  handlingUnauthorized = true

  const userStore = useUserStore(pinia)
  userStore.clear()

  const current = router.currentRoute.value
  if (current.path === '/login') {
    handlingUnauthorized = false
    return
  }

  void router
    .replace({ path: '/login', query: { redirect: current.fullPath } })
    .finally(() => {
      handlingUnauthorized = false
    })
})

app.mount('#app')
