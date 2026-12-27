package com.aolo.gateway.discovery;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Phase 4.2：网关 Nacos 单机服务发现配置（前缀 aolo.gateway.discovery）。
 * 默认关闭（enabled=false，使用 aolo.gateway.*-uri 静态上游）；Docker profile 默认开启。
 */
@Data
@ConfigurationProperties(prefix = "aolo.gateway.discovery")
public class GatewayDiscoveryProperties {

    /** 是否启用 Nacos 服务发现（关闭或发现失败时回退静态 AOLO_GATEWAY_*_URI）。 */
    private boolean enabled = false;

    /** Nacos 单机地址 host:port（HTTP 8848，客户端 gRPC 自动推导 9848）。 */
    private String serverAddr = "127.0.0.1:8848";

    /** 命名空间（默认 public，留空或 public 即公共命名空间）。 */
    private String namespace = "public";

    /** 分组。 */
    private String group = "DEFAULT_GROUP";

    /** Nacos 鉴权账号（默认关闭鉴权时为空）。 */
    private String username = "";

    /** Nacos 鉴权密码（默认关闭鉴权时为空）。 */
    private String password = "";

    /** 刷新 Nacos 健康实例快照的间隔。 */
    private Duration refreshInterval = Duration.ofSeconds(5);

    /** 账户域服务在 Nacos 的注册名。 */
    private String accountService = "aolo-account-service";

    /** 商品域服务在 Nacos 的注册名。 */
    private String productService = "aolo-product-service";

    /** 交易/资金域服务在 Nacos 的注册名。 */
    private String tradeService = "aolo-trade-service";

    /** admin-bff 聚合层在 Nacos 的注册名。 */
    private String backendService = "aolo-backend";

    /** 通知微服务在 Nacos 的注册名。 */
    private String notifyService = "aolo-notify-service";

    /** 智能客服服务在 Nacos 的注册名。 */
    private String agentService = "aolo-agent-service";
}
