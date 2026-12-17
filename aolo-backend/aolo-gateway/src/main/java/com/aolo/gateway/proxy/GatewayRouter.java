package com.aolo.gateway.proxy;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * 网关路由规则（路径 → 下游服务）。与 docker/nginx/frontend.conf 的路由表保持一致：
 * <ul>
 *   <li>/api/{member|merchant|platform}/notifications 及子路径、/api/ws/** → notify（通知域）</li>
 *   <li>账户域（Phase 3.3）：三端 /auth/**、/profile、/password，买家 /addresses/**，商家 /roles、/store、
 *       /sub-accounts/**、/penalties，平台 /rbac/**、/accounts/**、/merchant-accounts/**、/merchants/**、
 *       /penalties/**、/audit-logs、/audit-history，公开 /api/public/merchant/apply → account-service</li>
 *   <li>其余 /api/**、/uploads/**、/demo/** → backend（核心单体：商品/交易/看板 BFF/文件）</li>
 * </ul>
 */
@Component
public class GatewayRouter {

    public enum Route {
        ACCOUNT("account"),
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

    private static final Pattern ACCOUNT_AUTH = Pattern.compile("^/api/(member|merchant|platform)/auth(/.*)?$");
    private static final Pattern ACCOUNT_PROFILE_PASSWORD = Pattern.compile("^/api/(member|merchant|platform)/(profile|password)$");
    private static final Pattern ACCOUNT_MEMBER = Pattern.compile("^/api/member/addresses(/.*)?$");
    private static final Pattern ACCOUNT_MERCHANT = Pattern.compile(
            "^/api/merchant/(roles|store|sub-accounts(/.*)?|penalties/?)$");
    private static final Pattern ACCOUNT_PLATFORM = Pattern.compile(
            "^/api/platform/(rbac(/.*)?|accounts(/.*)?|merchant-accounts(/.*)?|merchants(/.*)?|penalties(/.*)?"
                    + "|audit-logs/?|audit-history/?)$");
    private static final Pattern ACCOUNT_PUBLIC = Pattern.compile("^/api/public/merchant/apply$");

    public Route route(String path) {
        if (NOTIFY_REST.matcher(path).matches() || NOTIFY_WS.matcher(path).matches()) {
            return Route.NOTIFY;
        }
        if (isAccountPath(path)) {
            return Route.ACCOUNT;
        }
        return Route.BACKEND;
    }

    private static boolean isAccountPath(String path) {
        return ACCOUNT_AUTH.matcher(path).matches()
                || ACCOUNT_PROFILE_PASSWORD.matcher(path).matches()
                || ACCOUNT_MEMBER.matcher(path).matches()
                || ACCOUNT_MERCHANT.matcher(path).matches()
                || ACCOUNT_PLATFORM.matcher(path).matches()
                || ACCOUNT_PUBLIC.matcher(path).matches();
    }
}
