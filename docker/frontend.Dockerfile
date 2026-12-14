# syntax=docker/dockerfile:1
# 三端共用前端镜像：node 构建 → nginx 静态托管。
# 缓存策略：index.html no-store、/assets/*（带 hash）一年强缓存，见 docker/nginx/frontend.conf。
ARG APP_DIR

FROM node:22-alpine AS build
ARG APP_DIR
ARG APP_VERSION=v3.3
ARG APP_BUILD_TIME=
ARG APP_GIT_SHA=
WORKDIR /app

# 依赖层单独缓存：改业务代码不会重装 node_modules
COPY ${APP_DIR}/package*.json ./
RUN --mount=type=cache,target=/root/.npm npm ci

COPY ${APP_DIR}/ ./
# 构建戳：未传参时用构建机当前时间，写进侧栏底部，肉眼即可分辨页面是哪次构建
RUN APP_BUILD_TIME="${APP_BUILD_TIME:-$(date '+%m-%d %H:%M')}" \
    && echo "frontend build: ${APP_VERSION} ${APP_BUILD_TIME} ${APP_GIT_SHA}" \
    && VITE_APP_VERSION="${APP_VERSION}" \
       VITE_BUILD_TIME="${APP_BUILD_TIME}" \
       VITE_GIT_SHA="${APP_GIT_SHA}" \
       npm run build

FROM nginx:1.27-alpine
COPY docker/nginx/frontend.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
