import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'
import './styles/tokens.css'
import './styles/index.css'
// design/platform-v33/styles.css 原样引入：06/07 六个页面直接复用样板类名（table.data / review-drawer / perm-table / as-card …）
import './styles/v33.css'
import './styles/v4.css'
import { installErrorReporter } from './utils/errorReporter'


const app = createApp(App)

app.use(createPinia())
app.use(router)


installErrorReporter({
  app: 'aolo-platform',
  vueApp: app,
  getRoute: () => router.currentRoute.value.fullPath,
  getRole: () => {
    try { return useAuthStore().user?.roleKey || 'PLATFORM_GUEST' } catch { return 'UNKNOWN' }
  },
})

app.mount('#app')
