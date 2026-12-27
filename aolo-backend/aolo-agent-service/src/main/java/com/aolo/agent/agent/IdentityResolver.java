package com.aolo.agent.agent;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.agent.web.BizException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * 解析请求身份：优先用 Authorization: Bearer <member token>（与各服务共享 Redis 会话），
 * 无有效登录态时用 X-Guest-Id 游客标识；两者都没有则拒绝。
 */
@Component
public class IdentityResolver {

    private static final Pattern GUEST_ID = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    private final StpLogic memberStpLogic;

    public IdentityResolver(@Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.memberStpLogic = memberStpLogic;
    }

    public ChatIdentity resolve(String authorization, String guestIdHeader) {
        String token = extractBearer(authorization);
        String guestId = validGuestId(guestIdHeader);
        if (token != null) {
            try {
                Object loginId = memberStpLogic.getLoginIdByToken(token);
                if (loginId != null) {
                    Long buyerId = Long.valueOf(String.valueOf(loginId));
                    return new ChatIdentity(buyerId, token, guestId);
                }
            } catch (Exception ignored) {
                // Token 无效/过期按未登录处理
            }
        }
        if (guestId != null) {
            return new ChatIdentity(null, null, guestId);
        }
        if (token != null) {
            throw new BizException(401, "未登录或 Token 失效");
        }
        throw new BizException(400, "缺少访客标识，请刷新页面后重试");
    }

    private static String extractBearer(String authorization) {
        if (authorization == null) {
            return null;
        }
        String trimmed = authorization.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = trimmed.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }

    private static String validGuestId(String header) {
        if (header == null) {
            return null;
        }
        String trimmed = header.trim();
        return GUEST_ID.matcher(trimmed).matches() ? trimmed : null;
    }
}
