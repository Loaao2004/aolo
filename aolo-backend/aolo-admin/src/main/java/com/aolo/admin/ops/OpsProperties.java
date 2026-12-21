package com.aolo.admin.ops;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 运维监管配置：Grafana / Prometheus 仅在内网地址访问，超管页面通过 BFF 只读代理查看。
 * 开发默认本机端口；Docker 由 compose 注入 grafana:3000 / prometheus:9090。
 */
@Data
@Component
@ConfigurationProperties(prefix = "aolo.ops")
public class OpsProperties {

    /** Grafana 内网地址（不直接暴露给浏览器）。 */
    private String grafanaBaseUrl = "http://127.0.0.1:3000";

    /** Prometheus 内网地址（仅状态探测用）。 */
    private String prometheusBaseUrl = "http://127.0.0.1:9090";

    /** BFF 代理访问 Grafana 时注入的 auth.proxy 用户名（Grafana 自动创建 Viewer 用户）。 */
    private String grafanaProxyUser = "aolo-ops-viewer";

    /** 超管内嵌 Grafana 的一次性会话票据有效期。 */
    private Duration ticketTtl = Duration.ofHours(1);

    /** 票据 Cookie 名。 */
    private String cookieName = "AOLO_OPS_TICKET";

    /** 票据 Cookie 路径：只在代理路径上发送。 */
    private String cookiePath = "/api/ops";

    /** 状态探测超时。 */
    private Duration healthTimeout = Duration.ofSeconds(2);

    /** Grafana 代理请求超时。 */
    private Duration proxyTimeout = Duration.ofSeconds(30);
}
