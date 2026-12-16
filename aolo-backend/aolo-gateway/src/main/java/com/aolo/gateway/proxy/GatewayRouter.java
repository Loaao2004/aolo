package com.aolo.gateway.proxy;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * 网关路由规则（路径 → 下游服务）。与 docker/nginx/frontend.conf 的路由表保持一致：
 * <ul>
 *   <li>/api/{member|merchant|platform}/notifications 及子路径、/api/ws/** → notify（通知域）</li>
 *   <li>其余 /api/**、/uploads/**、/demo/** → backend（核心单体）</li>
 * </ul>
 */
@Component
public class GatewayRouter {

    public enum Route {
        BACKEND("backend"),
        NOTIFY("notify");

        private final String tag;

        Route(String tag) {
            this.tag = tag;
        }

        public String tag() {
            return tag;
        }
    }

    private static final Pattern NOTIFY_REST = Pattern.compile("^/api/(member|merchant|platform)/notifications(/.*)?$");
    private static final Pattern NOTIFY_WS = Pattern.compile("^/api/ws(/.*)?$");

    public Route route(String path) {
        if (NOTIFY_REST.matcher(path).matches() || NOTIFY_WS.matcher(path).matches()) {
            return Route.NOTIFY;
        }
        return Route.BACKEND;
    }
}
