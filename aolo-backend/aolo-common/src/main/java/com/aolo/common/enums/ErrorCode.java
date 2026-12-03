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

    STOCK_INSUFFICIENT(1001, "库存不足"),
    PRODUCT_OFF_SHELF(1002, "商品已下架"),
    ORDER_STATUS_INVALID(1003, "订单状态不允许该操作"),
    DUPLICATE_SUBMIT(1004, "重复提交"),
    SUBMIT_TOKEN_INVALID(1005, "提交令牌无效或已过期"),
    SUBMIT_TOKEN_PROCESSING(1006, "提交令牌正在处理中"),
    STORE_NOT_CREATED(1007, "商家尚未创建店铺"),
    STORE_CLOSED(1008, "店铺不存在或已关闭");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
