package com.aolo.productservice.security;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpLogic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Phase 3.3：核心单体（product / trade / admin-bff）侧三端登录态校验。
 * 三端会话仍共享 Sa-Token Redis（token-name/prefix 与 account-service 一致），各服务自校验；
 * 本类与 aolo-auth 中 SaTokenConfig 口径一致（登录入口与注册白名单不变）。
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    private final StpLogic memberStpLogic = new StpLogic("member");
    private final StpLogic merchantStpLogic = new StpLogic("merchant");
    private final StpLogic platformStpLogic = new StpLogic("platform");

    @Bean
    @Primary
    public StpLogic memberStpLogic() {
        return memberStpLogic;
    }

    @Bean
    public StpLogic merchantStpLogic() {
        return merchantStpLogic;
    }

    @Bean
    public StpLogic platformStpLogic() {
        return platformStpLogic;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> {
            SaRouter.match("/api/member/**")
                    .notMatch("/api/member/auth/login", "/api/member/auth/register")
                    .check(r -> memberStpLogic.checkLogin());

            SaRouter.match("/api/merchant/**")
                    .notMatch("/api/merchant/auth/login")
                    .check(r -> merchantStpLogic.checkLogin());

            SaRouter.match("/api/platform/**")
                    .notMatch("/api/platform/auth/login")
                    .check(r -> platformStpLogic.checkLogin());
        })).addPathPatterns("/**").order(-1);
    }
}
