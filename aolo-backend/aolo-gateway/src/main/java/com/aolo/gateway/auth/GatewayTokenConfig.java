package com.aolo.gateway.auth;

import cn.dev33.satoken.stp.StpLogic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Phase 4.1：网关侧三套 StpLogic（member / merchant / platform），与各服务同名同配置，
 * 复用同一 Sa-Token Redis 会话（token 键 Authorization:<loginType>:token:<token>）。
 * 仅用于登录态校验，不注册 SaInterceptor；各服务仍保留自身校验。
 */
@Configuration
public class GatewayTokenConfig {

    @Bean
    @Primary
    public StpLogic memberStpLogic() {
        return new StpLogic("member");
    }

    @Bean
    public StpLogic merchantStpLogic() {
        return new StpLogic("merchant");
    }

    @Bean
    public StpLogic platformStpLogic() {
        return new StpLogic("platform");
    }
}
