package com.aolo.gateway.auth;

import cn.dev33.satoken.stp.StpLogic;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Phase 4.1：按端校验 Sa-Token 登录态。
 * 调用对应 StpLogic.getLoginIdByToken(token)：token 不存在/过期/已登出/跨端均返回 null；
 * 不做本地缓存（保证登出、踢人、禁用即时生效）；Redis 异常向上抛出，由过滤器 fail-closed 处理。
 */
@Component
public class GatewayTokenValidator {

    private final StpLogic memberStpLogic;
    private final StpLogic merchantStpLogic;
    private final StpLogic platformStpLogic;

    public GatewayTokenValidator(@Qualifier("memberStpLogic") StpLogic memberStpLogic,
                                 @Qualifier("merchantStpLogic") StpLogic merchantStpLogic,
                                 @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.memberStpLogic = memberStpLogic;
        this.merchantStpLogic = merchantStpLogic;
        this.platformStpLogic = platformStpLogic;
    }

    /**
     * @return 登录用户 ID；未登录/无效/跨端返回 null
     */
    public Long validate(AuthRequirement requirement, String token) {
        StpLogic stpLogic = stpLogicOf(requirement);
        if (stpLogic == null || token == null || token.isBlank()) {
            return null;
        }
        Object loginId = stpLogic.getLoginIdByToken(token);
        if (loginId == null) {
            return null;
        }
        try {
            return Long.valueOf(loginId.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private StpLogic stpLogicOf(AuthRequirement requirement) {
        if (requirement == AuthRequirement.MEMBER) {
            return memberStpLogic;
        }
        if (requirement == AuthRequirement.MERCHANT) {
            return merchantStpLogic;
        }
        if (requirement == AuthRequirement.PLATFORM) {
            return platformStpLogic;
        }
        return null;
    }
}
