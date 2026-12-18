package com.aolo.gateway.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Phase 4.1：统一解析/生成 X-Trace-Id（最先执行）。
 * 合法入站 X-Trace-Id（[A-Za-z0-9_-]{8,64}）沿用，否则生成 32 位 UUID；
 * 写入响应头、MDC（traceId）与 request attribute，供鉴权拒绝响应与代理转发共用同一 traceId。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayTraceFilter extends OncePerRequestFilter {

    public static final String TRACE_HEADER = "X-Trace-Id";
    public static final String TRACE_MDC_KEY = "traceId";
    public static final String TRACE_ATTR = GatewayTraceFilter.class.getName() + ".traceId";
    private static final Pattern VALID_TRACE_ID = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String traceId = resolve(request);
        request.setAttribute(TRACE_ATTR, traceId);
        response.setHeader(TRACE_HEADER, traceId);
        MDC.put(TRACE_MDC_KEY, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TRACE_MDC_KEY);
        }
    }

    /** 读取已解析的 traceId；未经过滤器（如单测直调）时兜底解析。 */
    public static String traceId(HttpServletRequest request) {
        Object value = request.getAttribute(TRACE_ATTR);
        if (value instanceof String traceId && !traceId.isBlank()) {
            return traceId;
        }
        String traceId = resolve(request);
        request.setAttribute(TRACE_ATTR, traceId);
        return traceId;
    }

    public static String resolve(HttpServletRequest request) {
        String traceId = request.getHeader(TRACE_HEADER);
        if (traceId == null || !VALID_TRACE_ID.matcher(traceId).matches()) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        return traceId;
    }
}
