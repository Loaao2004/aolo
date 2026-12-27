package com.aolo.agent.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;

/**
 * 基于 HttpServletResponse 的 SSE 输出：首次发送时才写响应头，保证之前的业务异常仍能按 JSON 返回。
 */
@Slf4j
public class ResponseSseSink implements SseSink {

    private final HttpServletResponse response;
    private final ObjectMapper mapper;
    private boolean started;
    private volatile boolean closed;

    public ResponseSseSink(HttpServletResponse response, ObjectMapper mapper) {
        this.response = response;
        this.mapper = mapper;
    }

    @Override
    public void send(String event, Object data) {
        if (closed) {
            return;
        }
        try {
            if (!started) {
                response.setStatus(HttpServletResponse.SC_OK);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.setContentType("text/event-stream;charset=UTF-8");
                response.setHeader("Cache-Control", "no-cache");
                response.setHeader("X-Accel-Buffering", "no");
                started = true;
            }
            String payload = "event: " + event + "\ndata: " + mapper.writeValueAsString(data) + "\n\n";
            response.getWriter().write(payload);
            response.getWriter().flush();
        } catch (Exception e) {
            closed = true;
            log.debug("SSE 客户端已断开: {}", e.getMessage());
        }
    }

    @Override
    public boolean isClosed() {
        return closed;
    }
}
