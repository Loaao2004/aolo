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
 *   <li>商品域（Phase 3.4）：/api/public/{home,products,categories,stores}/**、/api/merchant/{products,files}/**、
 *       /api/member/files/**、/api/platform/{product-audits,categories}/**、/uploads/** → product-service</li>
 *   <li>其余 /api/**、/demo/** → backend（核心单体：交易/资金/看板 BFF）</li>
 * </ul>
 */
@Component
public class GatewayRouter {

    public enum Route {
        ACCOUNT("account"),
        PRODUCT("product"),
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

    private static final Pattern PRODUCT_PUBLIC = Pattern.compile("^/api/public/(home|products|categories|stores)(/.*)?$");
    private static final Pattern PRODUCT_MERCHANT = Pattern.compile("^/api/merchant/(products|files)(/.*)?$");
    private static final Pattern PRODUCT_MEMBER_FILES = Pattern.compile("^/api/member/files(/.*)?$");
    private static final Pattern PRODUCT_PLATFORM = Pattern.compile("^/api/platform/(product-audits|categories)(/.*)?$");
    private static final Pattern PRODUCT_UPLOADS = Pattern.compile("^/uploads(/.*)?$");

    /** 后端 BFF 导出接口（路径落在 /api/merchant/products/** 下，但由 backend 的导出控制器提供，不走商品域）。 */
    private static final String BACKEND_MERCHANT_PRODUCT_EXPORT = "/api/merchant/products/export";

    public Route route(String path) {
        if (NOTIFY_REST.matcher(path).matches() || NOTIFY_WS.matcher(path).matches()) {
            return Route.NOTIFY;
        }
        if (isAccountPath(path)) {
            return Route.ACCOUNT;
        }
        if (BACKEND_MERCHANT_PRODUCT_EXPORT.equals(path)) {
            return Route.BACKEND;
        }
        if (isProductPath(path)) {
            return Route.PRODUCT;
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

    private static boolean isProductPath(String path) {
        return PRODUCT_PUBLIC.matcher(path).matches()
                || PRODUCT_MERCHANT.matcher(path).matches()
                || PRODUCT_MEMBER_FILES.matcher(path).matches()
                || PRODUCT_PLATFORM.matcher(path).matches()
                || PRODUCT_UPLOADS.matcher(path).matches();
    }
}
