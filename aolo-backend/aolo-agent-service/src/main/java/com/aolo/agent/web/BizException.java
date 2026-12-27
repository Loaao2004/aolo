package com.aolo.agent.web;

/**
 * 业务异常：沿用项目约定，业务码通过 R.code 返回（HTTP 200）。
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
