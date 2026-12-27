package com.aolo.gateway.proxy;

import com.aolo.gateway.config.GatewayProperties;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Phase 4.2：各路由上游池注册表。
 * 静态池来自 aolo.gateway.*-uri（AOLO_GATEWAY_*_URI，回退用）；Nacos 发现到的健康实例经 updateDiscovered 动态替换。
 */
@Component
public class UpstreamRegistry {

    private final Map<GatewayRouter.Route, RouteUpstreams> routes = new EnumMap<>(GatewayRouter.Route.class);

    public UpstreamRegistry(GatewayProperties properties) {
        routes.put(GatewayRouter.Route.ACCOUNT, new RouteUpstreams(properties.getAccountUri(), "http://127.0.0.1:8084"));
        routes.put(GatewayRouter.Route.TRADE, new RouteUpstreams(properties.getTradeUri(), "http://127.0.0.1:8086"));
        routes.put(GatewayRouter.Route.PRODUCT, new RouteUpstreams(properties.getProductUri(), "http://127.0.0.1:8085"));
        routes.put(GatewayRouter.Route.BACKEND, new RouteUpstreams(properties.getBackendUri(), "http://127.0.0.1:8082"));
        routes.put(GatewayRouter.Route.NOTIFY, new RouteUpstreams(properties.getNotifyUri(), "http://127.0.0.1:8083"));
        routes.put(GatewayRouter.Route.AGENT, new RouteUpstreams(properties.getAgentUri(), "http://127.0.0.1:8087"));
    }

    /** 当前生效上游池快照：Nacos 发现实例非空优先，否则静态回退池。 */
    public UpstreamPool current(GatewayRouter.Route route) {
        return routeUpstreams(route).current();
    }

    /** 更新某路由 Nacos 发现实例（空列表回退静态）；返回生效上游是否发生变化。 */
    public boolean updateDiscovered(GatewayRouter.Route route, List<String> uris) {
        return routeUpstreams(route).updateDiscovered(uris);
    }

    /** 某路由当前是否正在使用 Nacos 发现实例。 */
    public boolean usingDiscovered(GatewayRouter.Route route) {
        return routeUpstreams(route).usingDiscovered();
    }

    /** 静态回退池（只读用途：测试/诊断）。 */
    public UpstreamPool staticPool(GatewayRouter.Route route) {
        return routeUpstreams(route).staticPool();
    }

    private RouteUpstreams routeUpstreams(GatewayRouter.Route route) {
        RouteUpstreams routeUpstreams = routes.get(route);
        if (routeUpstreams == null) {
            throw new IllegalArgumentException("未知网关路由: " + route);
        }
        return routeUpstreams;
    }
}
