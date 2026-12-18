package com.aolo.gateway.auth;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * Phase 4.1 网关鉴权路径规则（纯函数，与各服务 SaTokenConfig 口径逐条对齐）：
 * <ul>
 *   <li>OPTIONS 预检放行；</li>
 *   <li>/api/public/**、/uploads/**、/demo/**、/api/ws/** 公开（WS 由 notify 握手校验）；</li>
 *   <li>/api/member/auth/login、/api/member/auth/register、/api/merchant/auth/login、/api/platform/auth/login 精确放行；</li>
 *   <li>/api/member/** → member 登录；/api/merchant/** → merchant 登录；/api/platform/** → platform 登录（logout 仍需登录）；</li>
 *   <li>其余路径 PASSTHROUGH（不改变现有行为）；</li>
 *   <li>含 ..、//、;、\、%2e、%2f、%5c、%00 或控制字符的歧义路径直接 BAD_REQUEST（防绕过）。</li>
 * </ul>
 */
@Component
public class GatewayAuthRules {

    private static final Set<String> PUBLIC_EXACT = Set.of(
            "/api/member/auth/login",
            "/api/member/auth/register",
            "/api/merchant/auth/login",
            "/api/platform/auth/login",
            "/api/public",
            "/uploads",
            "/demo",
            "/api/ws"
    );

    public AuthRequirement requirementFor(String method, String path) {
        if (method != null && "OPTIONS".equalsIgnoreCase(method)) {
            return AuthRequirement.PUBLIC;
        }
        if (path == null || path.isEmpty() || !path.startsWith("/")) {
            return AuthRequirement.PASSTHROUGH;
        }
        if (isSuspicious(path)) {
            return AuthRequirement.BAD_REQUEST;
        }
        if (isPublic(path)) {
            return AuthRequirement.PUBLIC;
        }
        if (matchesOrChild(path, "/api/member")) {
            return AuthRequirement.MEMBER;
        }
        if (matchesOrChild(path, "/api/merchant")) {
            return AuthRequirement.MERCHANT;
        }
        if (matchesOrChild(path, "/api/platform")) {
            return AuthRequirement.PLATFORM;
        }
        return AuthRequirement.PASSTHROUGH;
    }

    private static boolean isPublic(String path) {
        if (PUBLIC_EXACT.contains(path)) {
            return true;
        }
        return matchesOrChild(path, "/api/public")
                || matchesOrChild(path, "/uploads")
                || matchesOrChild(path, "/demo")
                || matchesOrChild(path, "/api/ws");
    }

    private static boolean matchesOrChild(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    /**
     * 歧义/可疑路径：防止 /api/public/../member/cart、编码斜杠/点、路径参数 ;、反斜杠等绕过前缀匹配。
     */
    private static boolean isSuspicious(String path) {
        if (path.contains("..") || path.contains("//") || path.contains(";") || path.contains("\\")) {
            return true;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.contains("%2e") || lower.contains("%2f") || lower.contains("%5c") || lower.contains("%00")) {
            return true;
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c < 0x20 || c == 0x7f) {
                return true;
            }
        }
        return false;
    }
}
