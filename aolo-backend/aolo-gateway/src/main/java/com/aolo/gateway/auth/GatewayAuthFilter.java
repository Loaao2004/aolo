package com.aolo.gateway.auth;

import com.aolo.gateway.proxy.GatewayRouter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Phase 4.1：网关统一鉴权过滤器（粗粒度登录态校验）。
 * 规则由 {@link GatewayAuthRules} 决定；有效 token 原样透传给下游（下游仍自校验 + RBAC）；
 * 无效/缺失/跨端/已登出 token 直接 401，Redis 异常 fail-closed 503，歧义路径 400。
 * 不记录 token 明文；不注入任何身份头；不做校验结果缓存（保证登出/禁用/踢人即时生效）。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class GatewayAuthFilter extends OncePerRequestFilter {

    static final String UNAUTHORIZED_MESSAGE = "未登录或 Token 失效";
    static final String UNAVAILABLE_MESSAGE = "网关鉴权服务暂不可用";
    static final String BAD_PATH_MESSAGE = "非法请求路径";

    private final GatewayAuthProperties properties;
    private final GatewayAuthRules rules;
    private final GatewayTokenValidator validator;
    private final GatewayRouter router;
    private final MeterRegistry meterRegistry;

    public GatewayAuthFilter(GatewayAuthProperties properties,
                             GatewayAuthRules rules,
                             GatewayTokenValidator validator,
                             GatewayRouter router,
                             MeterRegistry meterRegistry) {
        this.properties = properties;
        this.rules = rules;
        this.validator = validator;
        this.router = router;
        this.meterRegistry = meterRegistry;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!properties.isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        String method = request.getMethod();
        AuthRequirement requirement = rules.requirementFor(method, path);
        if (requirement == AuthRequirement.PUBLIC || requirement == AuthRequirement.PASSTHROUGH) {
            filterChain.doFilter(request, response);
            return;
        }
        String traceId = GatewayTraceFilter.traceId(request);
        if (requirement == AuthRequirement.BAD_REQUEST) {
            reject(request, response, method, path, traceId, HttpServletResponse.SC_BAD_REQUEST,
                    BAD_PATH_MESSAGE, "gateway", "bad_path");
            return;
        }
        String portal = requirement.name().toLowerCase(Locale.ROOT);
        String header = request.getHeader(properties.getTokenName());
        if (header == null || header.isBlank()) {
            reject(request, response, method, path, traceId, HttpServletResponse.SC_UNAUTHORIZED,
                    UNAUTHORIZED_MESSAGE, portal, "missing");
            return;
        }
        String token = parseToken(header, properties.getTokenPrefix());
        if (token == null) {
            reject(request, response, method, path, traceId, HttpServletResponse.SC_UNAUTHORIZED,
                    UNAUTHORIZED_MESSAGE, portal, "malformed");
            return;
        }
        Long loginId;
        try {
            loginId = validator.validate(requirement, token);
        } catch (RuntimeException e) {
            log.warn("网关鉴权依赖异常: {} {} traceId={} ({})", method, path, traceId, e.toString());
            reject(request, response, method, path, traceId, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    UNAVAILABLE_MESSAGE, portal, "redis_error");
            return;
        }
        if (loginId == null) {
            reject(request, response, method, path, traceId, HttpServletResponse.SC_UNAUTHORIZED,
                    UNAUTHORIZED_MESSAGE, portal, "invalid");
            return;
        }
        filterChain.doFilter(request, response);
    }

    /** 与 Sa-Token token-prefix=Bearer 解析口径一致：去掉 "Bearer " 前缀，token 不允许含空白。 */
    static String parseToken(String header, String tokenPrefix) {
        String value = header.trim();
        if (tokenPrefix != null && !tokenPrefix.isBlank()) {
            String prefixWithSpace = tokenPrefix + " ";
            if (!value.startsWith(prefixWithSpace)) {
                return null;
            }
            value = value.substring(prefixWithSpace.length()).trim();
        }
        if (value.isEmpty() || value.chars().anyMatch(Character::isWhitespace)) {
            return null;
        }
        return value;
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, String method, String path,
                        String traceId, int status, String message, String portal, String reason) throws IOException {
        String routeTag = router.route(path).tag();
        meterRegistry.counter("aolo.gateway.requests",
                "route", routeTag, "upstream", "gateway-auth", "status", String.valueOf(status)).increment();
        meterRegistry.counter("aolo.gateway.auth.rejected",
                "portal", portal, "reason", reason).increment();
        if (log.isDebugEnabled()) {
            log.debug("网关鉴权拒绝: {} {} portal={} reason={} traceId={} status={}",
                    method, path, portal, reason, traceId, status);
        }
        response.setHeader(GatewayTraceFilter.TRACE_HEADER, traceId);
        writeError(response, status, message);
    }

    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        byte[] body = ("{\"code\":" + status + ",\"msg\":\"" + message + "\",\"data\":null}")
                .getBytes(StandardCharsets.UTF_8);
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }
}
