package com.aolo.auth.config;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.platform.entity.PlatformAuditLog;
import com.aolo.account.platform.entity.PlatformUser;
import com.aolo.account.platform.mapper.PlatformUserMapper;
import com.aolo.account.platform.service.PlatformAuditService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * 平台写操作审计拦截器。
 */
@Slf4j
@Component
public class PlatformAuditInterceptor implements HandlerInterceptor {

    private static final String START_ATTR = "AOLO_AUDIT_START";
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "DELETE", "PATCH");

    private final PlatformAuditService auditService;
    private final PlatformUserMapper platformUserMapper;
    private final StpLogic platformStpLogic;
    private final ObjectMapper objectMapper;

    public PlatformAuditInterceptor(PlatformAuditService auditService,
                                    PlatformUserMapper platformUserMapper,
                                    @Qualifier("platformStpLogic") StpLogic platformStpLogic,
                                    ObjectMapper objectMapper) {
        this.auditService = auditService;
        this.platformUserMapper = platformUserMapper;
        this.platformStpLogic = platformStpLogic;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        request.setAttribute(START_ATTR, System.nanoTime());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        try {
            if (!(handler instanceof HandlerMethod handlerMethod)) {
                return;
            }
            String uri = request.getRequestURI();
            if (!uri.startsWith("/api/platform/")
                    || !WRITE_METHODS.contains(request.getMethod())
                    || "/api/platform/auth/login".equals(uri)) {
                return;
            }

            PlatformAuditLog log = new PlatformAuditLog();
            log.setMethod(request.getMethod());
            log.setPath(uri);
            log.setAction(handlerMethod.getMethod().getName());
            log.setIp(clientIp(request));
            log.setDurationMs(duration(request));
            fillActor(log);

            if (request instanceof ContentCachingRequestWrapper requestWrapper) {
                log.setRequestBody(mask(new String(requestWrapper.getContentAsByteArray(), StandardCharsets.UTF_8)));
            }

            int statusCode = response.getStatus();
            if (response instanceof ContentCachingResponseWrapper responseWrapper) {
                byte[] body = responseWrapper.getContentAsByteArray();
                if (body.length > 0) {
                    JsonNode node = objectMapper.readTree(body);
                    statusCode = node.path("code").asInt(statusCode);
                    if (statusCode != 200) {
                        log.setErrorMsg(truncate(node.path("msg").asText(null), 500));
                    }
                }
            }
            log.setStatusCode(statusCode);
            if (ex != null && !StringUtils.hasText(log.getErrorMsg())) {
                log.setErrorMsg(truncate(ex.getMessage(), 500));
            }
            auditService.save(log);
        } catch (Exception e) {
            log.warn("平台审计日志写入失败: {}", e.getMessage());
        }
    }

    private void fillActor(PlatformAuditLog auditLog) {
        try {
            Long userId = platformStpLogic.getLoginIdAsLong();
            auditLog.setUserId(userId);
            PlatformUser user = platformUserMapper.selectById(userId);
            if (user != null) {
                auditLog.setUsername(user.getUsername());
                auditLog.setRoleKey(user.getRoleKey());
            }
        } catch (Exception ignored) {
            // 未登录或会话失效时不记录操作人
        }
    }

    private int duration(HttpServletRequest request) {
        Object start = request.getAttribute(START_ATTR);
        if (start instanceof Long startNano) {
            return (int) ((System.nanoTime() - startNano) / 1_000_000);
        }
        return 0;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String mask(String body) {
        if (!StringUtils.hasText(body)) {
            return null;
        }
        String masked = body.replaceAll("(?i)(\"(?:old|new)?password\"\\s*:\\s*)\"[^\"]*\"", "$1\"***\"");
        return truncate(masked, 2000);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }
}
