package com.aolo.auth.config;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.account.platform.service.PlatformRbacService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.AntPathMatcher;

import java.util.List;
import java.util.Set;

/**
 * 统一接口权限规则：平台全部接口 + 商家写接口。
 * 在登录校验之后、Controller 参数校验之前执行。
 */
@Slf4j
@Service
public class ApiPermissionService {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private static final Set<String> PLATFORM_WHITELIST = Set.of(
            "/api/platform/auth/login",
            "/api/platform/auth/logout",
            "/api/platform/profile",
            "/api/platform/password",
            "/api/platform/rbac/menus/mine");

    private static final List<Rule> PLATFORM_RULES = List.of(
            new Rule("/api/platform/merchants/*/penalties", Set.of("POST"), "platform:penalty:manage"),
            new Rule("/api/platform/penalties", Set.of("*"), "platform:penalty:manage"),
            new Rule("/api/platform/penalties/*/revoke", Set.of("POST"), "platform:penalty:manage"),
            new Rule("/api/platform/merchant-accounts/**", Set.of("*"), "platform:merchant-account:manage"),
            new Rule("/api/platform/merchants/**", Set.of("*"), "platform:merchant:view"),
            new Rule("/api/platform/product-audits/**", Set.of("*"), "platform:product:audit"),
            new Rule("/api/platform/categories/**", Set.of("*"), "platform:category:manage"),
            new Rule("/api/platform/orders/**", Set.of("*"), "platform:order:view"),
            new Rule("/api/platform/after-sales/sla-config", Set.of("PUT"), "platform:after-sale:sla-config"),
            new Rule("/api/platform/after-sales/**", Set.of("*"), "platform:after-sale:view"),
            new Rule("/api/platform/coupons/**", Set.of("*"), "platform:coupon:manage"),
            new Rule("/api/platform/banners/**", Set.of("*"), "platform:banner:manage"),
            new Rule("/api/platform/seckill/**", Set.of("*"), "platform:seckill:manage"),
            new Rule("/api/platform/commission-rule", Set.of("*"), "platform:commission:view"),
            new Rule("/api/platform/commission-records/**", Set.of("*"), "platform:commission:view"),
            new Rule("/api/platform/settlements/generate", Set.of("POST"), "platform:settlement:audit"),
            new Rule("/api/platform/settlements/*/audit", Set.of("POST"), "platform:settlement:audit"),
            new Rule("/api/platform/settlements/*/pay", Set.of("POST"), "platform:settlement:audit"),
            new Rule("/api/platform/settlements/**", Set.of("*"), "platform:settlement:view"),
            new Rule("/api/platform/withdrawals/*/audit", Set.of("POST"), "platform:withdrawal:audit"),
            new Rule("/api/platform/withdrawals/*/pay", Set.of("POST"), "platform:withdrawal:audit"),
            new Rule("/api/platform/withdrawals/**", Set.of("*"), "platform:withdrawal:view"),
            new Rule("/api/platform/finance/**", Set.of("*"), "platform:settlement:view"),
            new Rule("/api/platform/notifications/**", Set.of("*"), "platform:dashboard:view"),
            new Rule("/api/platform/dashboard/**", Set.of("*"), "platform:dashboard:view"),
            new Rule("/api/platform/rbac/**", Set.of("*"), "platform:role:manage"),
            new Rule("/api/platform/accounts/**", Set.of("*"), "platform:account:manage"),
            new Rule("/api/platform/audit-logs", Set.of("*"), "platform:audit:view"),
            new Rule("/api/platform/audit-history", Set.of("*"), "platform:audit-history:view"));

    private static final Set<String> MERCHANT_WHITELIST = Set.of(
            "/api/merchant/auth/login",
            "/api/merchant/auth/logout",
            "/api/merchant/profile",
            "/api/merchant/password",
            "/api/merchant/roles",
            "/api/merchant/dashboard/overview",
            "/api/merchant/penalties",
            "/api/merchant/commissions");

    private static final List<Rule> MERCHANT_RULES = List.of(
            new Rule("/api/merchant/store", Set.of("POST", "PUT"), "merchant:store:manage"),
            new Rule("/api/merchant/sub-accounts", Set.of("*"), "merchant:sub-account:manage"),
            new Rule("/api/merchant/sub-accounts/**", Set.of("*"), "merchant:sub-account:manage"),
            new Rule("/api/merchant/products", Set.of("POST", "PUT", "DELETE"), "merchant:product:write"),
            new Rule("/api/merchant/products/**", Set.of("POST", "PUT", "DELETE"), "merchant:product:write"),
            new Rule("/api/merchant/files/upload", Set.of("POST"), "merchant:file:upload"),
            new Rule("/api/merchant/orders/*/ship", Set.of("POST"), "merchant:order:ship"),
            new Rule("/api/merchant/after-sales/**", Set.of("POST"), "merchant:after-sale:handle"),
            new Rule("/api/merchant/reviews/*/reply", Set.of("POST"), "merchant:review:reply"),
            new Rule("/api/merchant/withdrawals", Set.of("POST"), "merchant:finance:withdraw"));

    private final PlatformRbacService platformRbacService;
    private final MerchantPermissionService merchantPermissionService;
    private final StpLogic platformStpLogic;
    private final StpLogic merchantStpLogic;

    public ApiPermissionService(PlatformRbacService platformRbacService,
                                MerchantPermissionService merchantPermissionService,
                                @Qualifier("platformStpLogic") StpLogic platformStpLogic,
                                @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.platformRbacService = platformRbacService;
        this.merchantPermissionService = merchantPermissionService;
        this.platformStpLogic = platformStpLogic;
        this.merchantStpLogic = merchantStpLogic;
    }

    public void checkPlatform(String method, String path) {
        if (PLATFORM_WHITELIST.contains(path)) {
            return;
        }
        Long userId = platformStpLogic.getLoginIdAsLong();
        Rule rule = findRule(PLATFORM_RULES, method, path);
        if (rule == null) {
            log.warn("平台接口未配置权限规则: {} {}", method, path);
            throw new NotPermissionException("platform:route:unmapped", "platform");
        }
        if (!platformRbacService.permissionsOf(userId).contains(rule.permission())) {
            throw new NotPermissionException(rule.permission(), "platform");
        }
    }

    public void checkMerchant(String method, String path) {
        if (MERCHANT_WHITELIST.contains(path)) {
            return;
        }
        Rule rule = findRule(MERCHANT_RULES, method, path);
        if (rule == null) {
            return;
        }
        Long userId = merchantStpLogic.getLoginIdAsLong();
        if (!merchantPermissionService.permissionsOf(userId).contains(rule.permission())) {
            throw new NotPermissionException(rule.permission(), "merchant");
        }
    }

    private Rule findRule(List<Rule> rules, String method, String path) {
        for (Rule rule : rules) {
            if (rule.matches(method, path)) {
                return rule;
            }
        }
        return null;
    }

    private record Rule(String pattern, Set<String> methods, String permission) {

        boolean matches(String method, String path) {
            boolean methodMatched = methods.contains("*") || methods.contains(method);
            return methodMatched && MATCHER.match(pattern, path);
        }
    }
}
