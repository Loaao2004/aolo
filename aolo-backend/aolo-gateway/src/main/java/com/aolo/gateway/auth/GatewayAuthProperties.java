package com.aolo.gateway.auth;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Phase 4.1 网关统一鉴权配置。
 * enabled=false 为应急开关（关闭网关前置校验，请求直接透传给下游，仍由各服务自校验）。
 */
@Data
@ConfigurationProperties(prefix = "aolo.gateway.auth")
public class GatewayAuthProperties {

    /** 是否启用网关前置登录态校验（默认 true）。 */
    private boolean enabled = true;

    /** 与 Sa-Token 全局配置一致：token 请求头名。 */
    private String tokenName = "Authorization";

    /** 与 Sa-Token 全局配置一致：token 前缀（后跟一个空格）。 */
    private String tokenPrefix = "Bearer";
}
