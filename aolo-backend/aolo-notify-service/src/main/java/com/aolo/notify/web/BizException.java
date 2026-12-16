package com.aolo.notify.web;

/**
 * 业务异常：沿用单体约定，业务码通过 R.code 返回（HTTP 200），与 NotLogin/NotPermission 的 HTTP 401/403 区分。
 */
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
