package com.aolo.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 网关下游地址与超时配置。
 * 每个下游支持多实例（逗号分隔列表，如 http://backend:8082,http://backend2:8082），网关按请求轮询并在连接失败时切换下一实例。
 * 支持环境变量覆盖：AOLO_GATEWAY_BACKEND_URI / AOLO_GATEWAY_NOTIFY_URI / AOLO_GATEWAY_ACCOUNT_URI（Spring Boot 宽松绑定，逗号分隔多值）。
 */
@Data
@ConfigurationProperties(prefix = "aolo.gateway")
public class GatewayProperties {

    /** 核心单体地址列表（dev 默认本机 8082；docker profile 默认 http://backend:8082）。 */
    private List<String> backendUri = new ArrayList<>(List.of("http://127.0.0.1:8082"));

    /** 通知微服务地址列表（dev 默认本机 8083；docker profile 默认 http://notify:8083）。 */
    private List<String> notifyUri = new ArrayList<>(List.of("http://127.0.0.1:8083"));

    /** 账户域服务地址列表（Phase 3.3；dev 默认本机 8084；docker profile 默认 http://account:8084）。 */
    private List<String> accountUri = new ArrayList<>(List.of("http://127.0.0.1:8084"));

    /** 商品域服务地址列表（Phase 3.4；dev 默认本机 8085；docker profile 默认 http://product:8085）。 */
    private List<String> productUri = new ArrayList<>(List.of("http://127.0.0.1:8085"));

    /** 交易/资金域服务地址列表（Phase 3.5；dev 默认本机 8086；docker profile 默认 http://trade:8086）。 */
    private List<String> tradeUri = new ArrayList<>(List.of("http://127.0.0.1:8086"));

    /** 智能客服服务地址列表（dev 默认本机 8087；docker profile 默认 http://agent:8087）。 */
    private List<String> agentUri = new ArrayList<>(List.of("http://127.0.0.1:8087"));

    /** 与下游建立连接的超时时间。 */
    private Duration connectTimeout = Duration.ofSeconds(3);

    /** 单次转发等待下游响应的超时时间。 */
    private Duration requestTimeout = Duration.ofSeconds(60);
}
