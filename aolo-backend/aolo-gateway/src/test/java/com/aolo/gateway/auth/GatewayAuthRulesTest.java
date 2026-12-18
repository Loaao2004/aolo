package com.aolo.gateway.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Phase 4.1：网关鉴权路径规则单测（纯函数，无 Spring/Redis 依赖）。
 */
class GatewayAuthRulesTest {

    private final GatewayAuthRules rules = new GatewayAuthRules();

    @Test
    void publicPathsPassThrough() {
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/api/public/health"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/api/public"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/api/public/products/1"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/api/public/products/1/reviews"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("POST", "/api/public/merchant/apply"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/uploads"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/uploads/a/b.png"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/demo"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/demo/appliance.svg"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("GET", "/api/ws/notify"));
    }

    @Test
    void loginAndRegisterWhitelistExactMatch() {
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("POST", "/api/member/auth/login"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("POST", "/api/member/auth/register"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("POST", "/api/merchant/auth/login"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("POST", "/api/platform/auth/login"));
        // logout 不在白名单：与各服务 SaTokenConfig 一致，仍需登录态
        assertEquals(AuthRequirement.MEMBER, rules.requirementFor("POST", "/api/member/auth/logout"));
        assertEquals(AuthRequirement.MERCHANT, rules.requirementFor("POST", "/api/merchant/auth/logout"));
        assertEquals(AuthRequirement.PLATFORM, rules.requirementFor("POST", "/api/platform/auth/logout"));
    }

    @Test
    void memberMerchantPlatformProtected() {
        assertEquals(AuthRequirement.MEMBER, rules.requirementFor("GET", "/api/member"));
        assertEquals(AuthRequirement.MEMBER, rules.requirementFor("GET", "/api/member/cart"));
        assertEquals(AuthRequirement.MEMBER, rules.requirementFor("GET", "/api/member/orders?x=1".split("\\?")[0]));
        assertEquals(AuthRequirement.MEMBER, rules.requirementFor("POST", "/api/member/files/upload"));
        assertEquals(AuthRequirement.MERCHANT, rules.requirementFor("GET", "/api/merchant"));
        assertEquals(AuthRequirement.MERCHANT, rules.requirementFor("GET", "/api/merchant/orders"));
        assertEquals(AuthRequirement.MERCHANT, rules.requirementFor("GET", "/api/merchant/products/export"));
        assertEquals(AuthRequirement.PLATFORM, rules.requirementFor("GET", "/api/platform"));
        assertEquals(AuthRequirement.PLATFORM, rules.requirementFor("GET", "/api/platform/dashboard/overview"));
        assertEquals(AuthRequirement.PLATFORM, rules.requirementFor("PUT", "/api/platform/after-sales/sla-config"));
    }

    @Test
    void lookalikePathsAreNotTreatedAsProtectedOrPublic() {
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", "/api/publicx/health"));
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", "/uploadsx/a.png"));
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", "/demox/a.svg"));
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", "/api/memberx/cart"));
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", "/api/wsx/notify"));
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", "/swagger-ui.html"));
    }

    @Test
    void optionsPreflightAlwaysAllowed() {
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("OPTIONS", "/api/member/cart"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("options", "/api/platform/dashboard/overview"));
        assertEquals(AuthRequirement.PUBLIC, rules.requirementFor("OPTIONS", "/api/merchant/orders"));
    }

    @Test
    void suspiciousPathsRejected() {
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/public/../member/cart"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/public/%2e%2e/member/cart"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/public/%2E%2E/member/cart"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/public/%2fmember/cart"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "//api/member/cart"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/member;x/cart"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/member\\cart"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/member%5ccart"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/member/cart%00"));
        assertEquals(AuthRequirement.BAD_REQUEST, rules.requirementFor("GET", "/api/member/\u0001cart"));
    }

    @Test
    void invalidPathPassthrough() {
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", null));
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", ""));
        assertEquals(AuthRequirement.PASSTHROUGH, rules.requirementFor("GET", "no-leading-slash"));
    }
}
