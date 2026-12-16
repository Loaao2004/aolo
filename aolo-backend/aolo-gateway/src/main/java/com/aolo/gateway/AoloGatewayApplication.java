package com.aolo.gateway;

import com.aolo.gateway.config.GatewayProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 方案 B：独立 API 网关（端口 8080）。
 * 职责：统一 REST 入口，按路径把请求反向代理到核心单体（backend:8082）或通知微服务（notify:8083）；
 * 不参与鉴权与业务逻辑（沿用各服务自身的 Sa-Token/RBAC 校验）。
 * 说明：WebSocket 升级（/api/ws/notify）由边缘 Nginx（/api/ws/ → notify:8083）直通 notify，网关只代理 HTTP。
 */
@SpringBootApplication
@EnableConfigurationProperties(GatewayProperties.class)
public class AoloGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(AoloGatewayApplication.class, args);
    }
}
