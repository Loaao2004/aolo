import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import ElementPlusStyle from 'unplugin-element-plus/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

export default defineConfig({
  plugins: [
    vue(),
    AutoImport({ resolvers: [ElementPlusResolver()], dts: 'src/auto-imports.d.ts' }),
    Components({ resolvers: [ElementPlusResolver()], dts: 'src/components.d.ts' }),
    ElementPlusStyle(),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      // 方案 B：WS 升级直通通知微服务 notify:8083；其余 REST/静态资源统一走独立网关 aolo-gateway:8080
      '/api/ws': {
        target: 'ws://127.0.0.1:8083',
        changeOrigin: true,
        ws: true,
      },
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
      '/demo': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
      '/uploads': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
    },
  },

  build: {
    // Windows 下 esbuild 压缩大 chunk 会因临时文件删除失败而报 EPERM，改用 terser
    minify: 'terser',
    // 跳过 esbuild 的 chunk 降级转译：esnext 目标下只由 terser 压缩，避免大 chunk 的临时文件问题
    target: 'esnext',
    chunkSizeWarningLimit: 900,
    rollupOptions: {
      output: {
        manualChunks(id: string) {
          if (!id.includes('node_modules')) return
          if (id.includes('element-plus') || id.includes('@element-plus')) return 'element-plus'
          if (id.includes('@vue') || id.includes('vue-router') || id.includes('pinia') || id.includes('vue-demi')) return 'vue-vendor'
          return 'vendor'
        },
      },
    },
  },
})
