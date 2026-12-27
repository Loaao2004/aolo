package com.aolo.agent.llm;

/**
 * 模型调用异常（超时、HTTP 错误、响应格式异常等）。
 */
public class LlmException extends RuntimeException {

    public LlmException(String message) {
        super(message);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}
