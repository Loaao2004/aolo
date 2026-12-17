package com.aolo.productservice.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 注册统一接口权限拦截器（登录校验之后、审计拦截器之前）。
 */
@Configuration
public class ApiPermissionWebConfig implements WebMvcConfigurer {

    private final ApiPermissionInterceptor apiPermissionInterceptor;

    public ApiPermissionWebConfig(ApiPermissionInterceptor apiPermissionInterceptor) {
        this.apiPermissionInterceptor = apiPermissionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(apiPermissionInterceptor)
                .addPathPatterns("/api/platform/**", "/api/merchant/**")
                .order(0);
    }
}
