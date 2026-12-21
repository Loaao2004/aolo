package com.aolo.admin.ops;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/**
 * 超管运维监管页内嵌 Grafana 的只读代理（/api/ops/grafana/**）。
 * 该路径不经平台 Sa-Token 头（iframe 子请求无法附加 Authorization），由 HttpOnly 短期票据 Cookie 鉴权；
 * 票据只能由 {@link OpsController#embedTicket} 在平台登录 + SUPER_ADMIN 校验后签发。
 * 网关对 /api/ops/** 为 PASSTHROUGH，转发到 BFF 后再由这里校验票据；未持有效票据一律 401。
 */
@RestController
public class OpsProxyController {

    /**
     * Grafana 11 前端在进入看板时会读取 document.cookie 中的 grafana_session_expiry 并调度
     * POST /api/user/auth-tokens/rotate 轮换会话；auth.proxy 免登录没有 Grafana 会话，直接转发会返回 401
     * （invalid session token），前端收到 401 会 reload，若同机 localhost 残留旧 Grafana 管理台的过期
     * expiry Cookie 就会陷入「加载→401→刷新」死循环。这里在票据校验通过后直接返回 200 并刷新 expiry Cookie，
     * 让前端把下次轮换排到远期（轮换本身对只读 auth.proxy 会话无意义）。
     */
    private static final String ROTATE_PATH = OpsGrafanaClient.PROXY_PREFIX + "/api/user/auth-tokens/rotate";
    private static final String SESSION_EXPIRY_COOKIE = "grafana_session_expiry";
    private static final Duration ROTATE_EXPIRY_TTL = Duration.ofDays(7);

    private final OpsProperties properties;
    private final OpsTicketService ticketService;
    private final OpsGrafanaClient opsGrafanaClient;

    public OpsProxyController(OpsProperties properties,
                              OpsTicketService ticketService,
                              OpsGrafanaClient opsGrafanaClient) {
        this.properties = properties;
        this.ticketService = ticketService;
        this.opsGrafanaClient = opsGrafanaClient;
    }

    @RequestMapping({OpsGrafanaClient.PROXY_PREFIX, OpsGrafanaClient.PROXY_PREFIX + "/**"})
    public void proxy(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String ticket = readTicket(request);
        Long userId = ticketService.resolve(ticket);
        if (userId == null) {
            writeUnauthorized(response);
            return;
        }
        if ("POST".equalsIgnoreCase(request.getMethod()) && ROTATE_PATH.equals(request.getRequestURI())) {
            writeRotateOk(response);
            return;
        }
        opsGrafanaClient.forward(request, response);
    }

    /** 应答 Grafana 前端的会话轮换请求：返回 200 并把 grafana_session_expiry 续到远期（路径与代理子路径一致，优先级高于旧根路径 Cookie）。 */
    private void writeRotateOk(HttpServletResponse response) throws IOException {
        long expiresAt = Instant.now().getEpochSecond() + ROTATE_EXPIRY_TTL.toSeconds();
        ResponseCookie expiry = ResponseCookie.from(SESSION_EXPIRY_COOKIE, String.valueOf(expiresAt))
                .httpOnly(false)
                .secure(false)
                .path(OpsGrafanaClient.PROXY_PREFIX)
                .sameSite("Lax")
                .maxAge(ROTATE_EXPIRY_TTL)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, expiry.toString());
        byte[] body = "{\"message\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }

    private String readTicket(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (properties.getCookieName().equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        byte[] body = "{\"code\":401,\"msg\":\"运维监管会话已失效，请刷新运维监管页面\",\"data\":null}"
                .getBytes(StandardCharsets.UTF_8);
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }
}
