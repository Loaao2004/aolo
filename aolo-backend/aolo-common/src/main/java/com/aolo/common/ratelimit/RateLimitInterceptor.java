package com.aolo.common.ratelimit;

import com.aolo.common.metrics.BusinessMetrics;
import com.aolo.common.response.R;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * 固定窗口限流拦截器：Redis INCR + 首次设置过期时间；Redis 异常时放行（fail-open）。
 */
@Slf4j
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final String KEY_PREFIX = "aolo:rl:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final BusinessMetrics metrics;

    public RateLimitInterceptor(StringRedisTemplate redisTemplate,
                                ObjectMapper objectMapper,
                                BusinessMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        RateLimit rateLimit = handlerMethod.getMethodAnnotation(RateLimit.class);
        if (rateLimit == null) {
            return true;
        }
        String key = KEY_PREFIX + rateLimit.name() + ":" + identity(request, rateLimit.scope());
        long count;
        try {
            Long value = redisTemplate.opsForValue().increment(key);
            count = value == null ? 1L : value;
            if (count == 1L) {
                redisTemplate.expire(key, Duration.ofSeconds(rateLimit.windowSeconds()));
            }
        } catch (Exception e) {
            log.warn("限流 Redis 异常，放行请求 key={}: {}", key, e.getMessage());
            return true;
        }
        if (count <= rateLimit.limit()) {
            return true;
        }
        metrics.rateLimited(rateLimit.name());
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        response.setStatus(429);
        if (ttl != null && ttl > 0) {
            response.setHeader("Retry-After", String.valueOf(ttl));
        }
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(R.fail(429, "请求过于频繁，请稍后再试")));
        return false;
    }

    private String identity(HttpServletRequest request, RateLimit.Scope scope) {
        if (scope == RateLimit.Scope.TOKEN) {
            String authorization = request.getHeader("Authorization");
            if (authorization != null && !authorization.isBlank()) {
                String token = authorization.startsWith("Bearer ")
                        ? authorization.substring(7).trim() : authorization.trim();
                if (!token.isEmpty()) {
                    return "t" + Integer.toHexString(token.hashCode());
                }
            }
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = forwarded != null && !forwarded.isBlank()
                ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
        return "ip" + ip;
    }
}
