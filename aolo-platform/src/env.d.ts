/// <reference types="vite/client" />

/** 构建期注入（见 docker/frontend.Dockerfile 的 VITE_* 环境变量） */
interface ImportMetaEnv {
  readonly VITE_APP_VERSION?: string
  readonly VITE_BUILD_TIME?: string
  readonly VITE_GIT_SHA?: string
}
