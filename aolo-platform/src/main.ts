import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'
import './styles/index.css'
import { installErrorReporter } from './utils/errorReporter'


const app = createApp(App)

app.use(createPinia())
app.use(router)
app.use(ElementPlus, { locale: zhCn })

installErrorReporter({
  app: 'aolo-platform',
  vueApp: app,
  getRoute: () => router.currentRoute.value.fullPath,
  getRole: () => {
    try { return useAuthStore().user?.roleKey || 'PLATFORM_GUEST' } catch { return 'UNKNOWN' }
  },
})

app.mount('#app')
