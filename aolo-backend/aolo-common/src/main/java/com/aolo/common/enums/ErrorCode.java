package com.aolo.common.enums;

import lombok.Getter;

/**
 * 统一错误码。
 */
@Getter
public enum ErrorCode {

    SUCCESS(200, "success"),
    BAD_REQUEST(400, "参数错误"),
    UNAUTHORIZED(401, "未登录或 Token 失效"),
    FORBIDDEN(403, "无权限"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "业务冲突"),
    SERVER_ERROR(500, "服务端异常"),

    STORE_NOT_CREATED(1007, "商家尚未创建店铺");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
