import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'
import './styles/index.css'
import './styles/tokens.css'
import './styles/v33.css'
import './styles/v4.css'
import { installErrorReporter } from './utils/errorReporter'

const app = createApp(App)
app.use(createPinia())
app.use(router)

installErrorReporter({
  app: 'aolo-web',
  vueApp: app,
  getRoute: () => router.currentRoute.value.fullPath,
  getRole: () => {
    try { return useAuthStore().isLogin ? 'BUYER' : 'GUEST' } catch { return 'UNKNOWN' }
  },
})

app.mount('#app')
