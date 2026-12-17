package com.aolo.productservice.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 注册平台审计拦截器。
 */
@Configuration
public class PlatformAuditWebConfig implements WebMvcConfigurer {

    private final PlatformAuditInterceptor platformAuditInterceptor;

    public PlatformAuditWebConfig(PlatformAuditInterceptor platformAuditInterceptor) {
        this.platformAuditInterceptor = platformAuditInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(platformAuditInterceptor)
                .addPathPatterns("/api/platform/**")
                .order(1);
    }
}
