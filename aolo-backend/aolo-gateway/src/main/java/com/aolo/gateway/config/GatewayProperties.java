package com.aolo.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 网关下游地址与超时配置。
 * 支持环境变量覆盖：AOLO_GATEWAY_BACKEND_URI / AOLO_GATEWAY_NOTIFY_URI（Spring Boot 宽松绑定）。
 */
@Data
@ConfigurationProperties(prefix = "aolo.gateway")
public class GatewayProperties {

    /** 核心单体地址（dev 默认本机 8082；docker profile 默认 http://backend:8082）。 */
    private String backendUri = "http://127.0.0.1:8082";

    /** 通知微服务地址（dev 默认本机 8083；docker profile 默认 http://notify:8083）。 */
    private String notifyUri = "http://127.0.0.1:8083";

    /** 与下游建立连接的超时时间。 */
    private Duration connectTimeout = Duration.ofSeconds(3);

    /** 单次转发等待下游响应的超时时间。 */
    private Duration requestTimeout = Duration.ofSeconds(60);
}
