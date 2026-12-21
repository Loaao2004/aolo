package com.aolo.admin.ops;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * 平台「运维监管」接口（仅超级管理员）：
 * - 状态与告警中心数据由 BFF 访问内网 Prometheus / Grafana 后返回中文结果；
 * - 内嵌 Grafana 看板使用短期票据 Cookie（HttpOnly，Path=/api/ops），由 BFF 只读代理校验；
 * - 除平台权限点 platform:ops:view 外，所有接口再做 SUPER_ADMIN 角色校验，防止权限误授给其他角色。
 */
@Tag(name = "平台运维监管")
@RestController
@RequestMapping("/api/platform/ops")
public class OpsController {

    private final OpsProperties properties;
    private final OpsGrafanaClient opsGrafanaClient;
    private final OpsTicketService ticketService;
    private final StpLogic platformStpLogic;

    public OpsController(OpsProperties properties,
                         OpsGrafanaClient opsGrafanaClient,
                         OpsTicketService ticketService,
                         @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.properties = properties;
        this.opsGrafanaClient = opsGrafanaClient;
        this.ticketService = ticketService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "运维监控状态与看板入口")
    @GetMapping("/status")
    public R<OpsModels.Status> status() {
        requireSuperAdmin();
        return R.ok(opsGrafanaClient.status());
    }

    @Operation(summary = "当前活动告警（中文告警中心）")
    @GetMapping("/alerts")
    public R<OpsModels.Alerts> alerts() {
        requireSuperAdmin();
        return R.ok(opsGrafanaClient.alerts());
    }

    @Operation(summary = "签发内嵌 Grafana 短期票据（HttpOnly Cookie）")
    @PostMapping("/embed-ticket")
    public R<OpsModels.Ticket> embedTicket(HttpServletResponse response) {
        requireSuperAdmin();
        Long userId = platformStpLogic.getLoginIdAsLong();
        String ticket = ticketService.issue(userId);
        response.addHeader(HttpHeaders.SET_COOKIE, ticketCookie(ticket, properties.getTicketTtl()).toString());
        return R.ok(new OpsModels.Ticket(properties.getTicketTtl().toSeconds()));
    }

    @Operation(summary = "吊销当前超管的内嵌 Grafana 票据并清除 Cookie")
    @DeleteMapping("/embed-ticket")
    public R<Void> revokeTicket(HttpServletResponse response) {
        requireSuperAdmin();
        // 票据 Cookie 的 Path=/api/ops，本接口收不到它，因此按当前超管身份整批吊销
        ticketService.revokeAllForUser(platformStpLogic.getLoginIdAsLong());
        response.addHeader(HttpHeaders.SET_COOKIE, ticketCookie("", Duration.ZERO).toString());
        return R.ok();
    }

    private void requireSuperAdmin() {
        platformStpLogic.checkRole("SUPER_ADMIN");
    }

    private ResponseCookie ticketCookie(String value, Duration maxAge) {
        return ResponseCookie.from(properties.getCookieName(), value)
                .httpOnly(true)
                .secure(false)
                .path(properties.getCookiePath())
                .sameSite("Lax")
                .maxAge(maxAge)
                .build();
    }
}
