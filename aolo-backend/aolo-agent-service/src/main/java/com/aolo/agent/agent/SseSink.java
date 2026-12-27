package com.aolo.agent.agent;

/**
 * SSE 输出抽象：生产走 HttpServletResponse，测试可用内存实现。
 */
public interface SseSink {

    void send(String event, Object data);

    boolean isClosed();
}
