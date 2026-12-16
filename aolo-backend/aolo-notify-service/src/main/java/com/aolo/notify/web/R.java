package com.aolo.notify.web;

/**
 * 统一响应结构（与核心单体 com.aolo.common.response.R 的 JSON 契约一致：{code,msg,data}）。
 * notify 服务保持自包含，不依赖 aolo-common（避免带入 MyBatis-Plus 等单体组件）。
 */
public record R<T>(int code, String msg, T data) {

    public static <T> R<T> ok(T data) {
        return new R<>(200, "success", data);
    }

    public static R<Void> ok() {
        return new R<>(200, "success", null);
    }

    public static <T> R<T> fail(int code, String msg) {
        return new R<>(code, msg, null);
    }
}
