package com.aolo.registry;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Phase 4.2：Nacos 单机服务自注册自动配置。
 * 仅当 aolo.registry.nacos.enabled=true 时生效；业务服务只需引入 aolo-registry 依赖并开启配置，无需改动业务代码。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "aolo.registry.nacos", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(NacosRegistryProperties.class)
public class NacosRegistryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "aolo.registry.nacos", name = "register-enabled", havingValue = "true", matchIfMissing = true)
    public NacosServiceRegistrar nacosServiceRegistrar(NacosRegistryProperties properties, Environment environment) {
        return new NacosServiceRegistrar(properties, environment);
    }
}
