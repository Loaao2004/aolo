package com.aolo.productservice.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 统一接口权限拦截器，在登录校验之后、参数校验之前执行。
 */
@Component
public class ApiPermissionInterceptor implements HandlerInterceptor {

    private final ApiPermissionService apiPermissionService;

    public ApiPermissionInterceptor(ApiPermissionService apiPermissionService) {
        this.apiPermissionService = apiPermissionService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (path.startsWith("/api/platform/")) {
            apiPermissionService.checkPlatform(method, path);
        } else if (path.startsWith("/api/merchant/")) {
            apiPermissionService.checkMerchant(method, path);
        }
        return true;
    }
}
