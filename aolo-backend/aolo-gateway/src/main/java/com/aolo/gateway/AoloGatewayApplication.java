package com.aolo.gateway;

import com.aolo.gateway.auth.GatewayAuthProperties;
import com.aolo.gateway.config.GatewayProperties;
import com.aolo.gateway.discovery.GatewayDiscoveryProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 方案 B：独立 API 网关（端口 8081）。
 * 职责：统一 REST 入口，按路径把请求反向代理到账户/商品/交易/后端聚合/通知服务；
 * Phase 4.1 起在网关前置做三端登录态统一校验（Sa-Token 共享 Redis 会话，粗粒度认证），
 * 各服务仍保留自身 Sa-Token/RBAC/业务校验作为纵深防御；
 * Phase 4.2 起支持从 Nacos 单机发现下游健康实例（不可用/无实例时回退 AOLO_GATEWAY_*_URI 静态上游）。
 * 说明：WebSocket 升级（/api/ws/notify）由边缘 Nginx（/api/ws/ → notify:8083）直通 notify，网关只代理 HTTP。
 */
@SpringBootApplication
@EnableConfigurationProperties({GatewayProperties.class, GatewayAuthProperties.class, GatewayDiscoveryProperties.class})
public class AoloGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(AoloGatewayApplication.class, args);
    }
}
