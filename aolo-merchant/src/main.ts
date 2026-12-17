import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'
import './styles/index.css'
import './styles/v33.css'
import './styles/v4.css'
import { installErrorReporter } from './utils/errorReporter'
import { installIconSprite } from './utils/icons'

const app = createApp(App)
app.use(createPinia())
app.use(router)

installErrorReporter({
  app: 'aolo-merchant',
  vueApp: app,
  getRoute: () => router.currentRoute.value.fullPath,
  getRole: () => {
    try { return useAuthStore().user?.roleKey || 'MERCHANT_GUEST' } catch { return 'UNKNOWN' }
  },
})

installIconSprite()
app.mount('#app')
