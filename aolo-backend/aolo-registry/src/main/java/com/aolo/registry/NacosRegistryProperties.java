package com.aolo.registry;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Phase 4.2：Nacos 单机服务注册配置（前缀 aolo.registry.nacos；支持环境变量 AOLO_REGISTRY_NACOS_* 覆盖）。
 * 默认关闭（enabled=false），本地 dev 零影响；Docker/CI 通过环境变量开启。
 */
@Data
@ConfigurationProperties(prefix = "aolo.registry.nacos")
public class NacosRegistryProperties {

    /** 是否启用 Nacos 自注册（默认关闭；Docker profile 默认开启）。 */
    private boolean enabled = false;

    /** 是否执行注册（false 时不注册，仅保留配置）。 */
    private boolean registerEnabled = true;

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

    /** 注册服务名；留空时取 spring.application.name。 */
    private String serviceName = "";

    /** 注册 IP；留空时自动探测本机非回环 IPv4（Docker 容器为容器 IP）。 */
    private String ip = "";

    /** 注册端口；&lt;=0 时取 server.port（默认 8080）。 */
    private int port = 0;

    /** 注册失败重试间隔。 */
    private Duration retryInterval = Duration.ofSeconds(5);

    /** 已注册后幂等续报间隔（兜底 Nacos 重启/断连后的自动恢复注册）。 */
    private Duration reRegisterInterval = Duration.ofSeconds(15);
}
