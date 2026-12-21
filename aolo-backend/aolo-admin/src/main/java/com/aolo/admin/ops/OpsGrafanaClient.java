package com.aolo.admin.ops;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 运维监管只读代理：访问内网 Grafana / Prometheus（不直接暴露给浏览器）。
 * - /api/ops/grafana/** 由超管页面 iframe 访问：BFF 校验短期票据后转发，剥离前缀并注入 auth.proxy 头；
 * - Grafana 按 Viewer 身份只读查看预置看板，管理后台与编辑能力仍使用 Grafana 自身登录（不开放给页面）。
 */
@Slf4j
@Component
public class OpsGrafanaClient {

    /** 浏览器访问的 Grafana 代理前缀（Grafana root_url 的子路径与之一致）。 */
    public static final String PROXY_PREFIX = "/api/ops/grafana";

    private static final Set<String> SKIP_REQUEST_HEADERS = Set.of(
            "host", "content-length", "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "expect", "accept-encoding",
            "authorization", "x-webauth-user", "x-webauth-email", "x-forwarded-for", "x-real-ip",
            "x-forwarded-proto", "x-forwarded-host",
            // 不透传任何浏览器 Cookie：同机 localhost 下若残留 Grafana 自身会话 Cookie（grafana_session，如曾登录
            // 127.0.0.1:3000 管理台），Grafana 会转入 Cookie 鉴权并对 POST/字体等带 Origin 的请求做 CSRF 校验，
            // 因代理子路径与页面 Origin 不同而返回 403 origin not allowed；统一只由 auth.proxy 头认证。
            "cookie");

    private static final Set<String> SKIP_RESPONSE_HEADERS = Set.of(
            "content-length", "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "date", "x-frame-options");

    private final OpsProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public OpsGrafanaClient(OpsProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** 探测 Grafana / Prometheus 健康状态并返回可嵌入的看板入口。 */
    public OpsModels.Status status() {
        boolean grafanaUp = ping(grafanaBase() + "/api/health");
        boolean prometheusUp = ping(prometheusBase() + "/-/ready");
        boolean enabled = grafanaUp && prometheusUp;
        String message;
        if (enabled) {
            message = "监控服务运行正常";
        } else if (!grafanaUp && !prometheusUp) {
            message = "监控服务未启用，请先启动 observability（Prometheus + Grafana）";
        } else if (!grafanaUp) {
            message = "Grafana 未就绪，请检查 observability 容器";
        } else {
            message = "Prometheus 未就绪，请检查 observability 容器";
        }
        return new OpsModels.Status(enabled, grafanaUp, prometheusUp, message, dashboards());
    }

    /**
     * 读取 Grafana 统一告警规则状态（/api/prometheus/grafana/api/v1/rules，Viewer 可读，含 firing/pending/inactive）：
     * 返回当前 firing/pending 的规则为活动告警（中文状态/级别由 BFF 映射），并带已配置规则总数。
     */
    public OpsModels.Alerts alerts() {
        if (!ping(grafanaBase() + "/api/health")) {
            return new OpsModels.Alerts(false, "监控服务未启用", List.of(), 0);
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create(grafanaBase() + "/api/prometheus/grafana/api/v1/rules"))
                    .timeout(Duration.ofSeconds(3))
                    .header("Accept", "application/json")
                    .header("X-WEBAUTH-USER", properties.getGrafanaProxyUser())
                    .header("X-WEBAUTH-EMAIL", proxyEmail())
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                log.warn("读取 Grafana 告警失败: status={}", response.statusCode());
                return new OpsModels.Alerts(true, "告警数据暂时不可用", List.of(), 0);
            }
            JsonNode root = objectMapper.readTree(response.body());
            List<OpsModels.Alert> alerts = new ArrayList<>();
            int totalRules = 0;
            JsonNode groups = root.path("data").path("groups");
            if (groups.isArray()) {
                for (JsonNode group : groups) {
                    JsonNode rules = group.path("rules");
                    if (!rules.isArray()) {
                        continue;
                    }
                    for (JsonNode rule : rules) {
                        if (!"alerting".equals(rule.path("type").asText("alerting"))) {
                            continue;
                        }
                        totalRules++;
                        String rawState = rule.path("state").asText("inactive").toLowerCase(Locale.ROOT);
                        if (!"firing".equals(rawState) && !"pending".equals(rawState)) {
                            continue;
                        }
                        JsonNode labels = rule.path("labels");
                        JsonNode annotations = rule.path("annotations");
                        String name = rule.path("name").asText("未命名告警");
                        String severity = labels.path("severity").asText("warning").toLowerCase(Locale.ROOT);
                        String summary = annotations.path("summary").asText(annotations.path("description").asText(""));
                        String activeAt = activeAtOf(rule, rawState);
                        alerts.add(new OpsModels.Alert(name, rawState, stateLabel(rawState), severity,
                                severityLabel(severity), summary, activeAt));
                    }
                }
            }
            return new OpsModels.Alerts(true, "", alerts, totalRules);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new OpsModels.Alerts(true, "告警数据暂时不可用", List.of(), 0);
        } catch (Exception e) {
            log.warn("读取 Grafana 告警异常: {}", e.toString());
            return new OpsModels.Alerts(true, "告警数据暂时不可用", List.of(), 0);
        }
    }

    /** 活动告警的触发时间：优先取首条 alert 的 activeAt，退回规则最近评估时间。 */
    private static String activeAtOf(JsonNode rule, String state) {
        JsonNode activeAlerts = rule.path("alerts");
        if (activeAlerts.isArray()) {
            for (JsonNode item : activeAlerts) {
                String itemState = item.path("state").asText("");
                if (itemState.isEmpty() || state.equalsIgnoreCase(itemState)) {
                    String activeAt = item.path("activeAt").asText("");
                    if (!activeAt.isEmpty()) {
                        return activeAt;
                    }
                }
            }
        }
        return rule.path("lastEvaluation").asText("");
    }

    /** 将 /api/ops/grafana/** 转发到内网 Grafana（剥离代理前缀；保留查询串）。 */
    public void forward(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String uri = request.getRequestURI();
        String rest = uri.startsWith(PROXY_PREFIX) ? uri.substring(PROXY_PREFIX.length()) : "/";
        if (rest.isEmpty()) {
            rest = "/";
        }
        String query = request.getQueryString();
        String target = grafanaBase() + rest + (query == null || query.isEmpty() ? "" : "?" + query);
        String method = request.getMethod();
        byte[] requestBody = "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)
                ? new byte[0] : request.getInputStream().readAllBytes();

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(target))
                .timeout(properties.getProxyTimeout())
                .method(method, requestBody.length == 0
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofByteArray(requestBody));

        Enumeration<String> headerNames = request.getHeaderNames();
        while (headerNames != null && headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            String lower = name.toLowerCase(Locale.ROOT);
            if (SKIP_REQUEST_HEADERS.contains(lower)) {
                continue;
            }
            Enumeration<String> values = request.getHeaders(name);
            while (values != null && values.hasMoreElements()) {
                String value = values.nextElement();
                if (value == null || value.isEmpty()) {
                    continue;
                }
                try {
                    builder.header(name, value);
                } catch (IllegalArgumentException ignored) {
                    // JDK HttpClient 限制的头直接忽略（Host/Content-Length 等已在上面过滤）
                }
            }
        }
        // 仅由 BFF 注入可信 auth.proxy 身份；客户端传入的 X-WEBAUTH-* 已在过滤表中剥离
        builder.header("X-WEBAUTH-USER", properties.getGrafanaProxyUser());
        builder.header("X-WEBAUTH-EMAIL", proxyEmail());

        try {
            HttpResponse<byte[]> upstream = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            copyResponseHeaders(upstream, response);
            response.setStatus(upstream.statusCode());
            byte[] responseBody = upstream.body();
            if (responseBody != null && responseBody.length > 0) {
                response.setContentLength(responseBody.length);
                response.getOutputStream().write(responseBody);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            writeError(response, HttpServletResponse.SC_SERVICE_UNAVAILABLE, "运维监控服务暂不可用");
        } catch (IOException e) {
            log.warn("运维监管 Grafana 代理失败: {} {} ({})", method, uri, e.toString());
            writeError(response, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "运维监控服务暂不可用，请确认 observability 已启动");
        }
    }

    private List<OpsModels.Dashboard> dashboards() {
        return List.of(
                new OpsModels.Dashboard("overview", "后端服务总览", "aolo-overview",
                        PROXY_PREFIX + "/d/aolo-overview/overview?orgId=1&from=now-1h&to=now&refresh=30s&kiosk"),
                new OpsModels.Dashboard("microservices", "通知域与网关", "aolo-microservices",
                        PROXY_PREFIX + "/d/aolo-microservices/microservices?orgId=1&from=now-1h&to=now&refresh=30s&kiosk"));
    }

    private void copyResponseHeaders(HttpResponse<byte[]> upstream, HttpServletResponse response) {
        for (var entry : upstream.headers().map().entrySet()) {
            String lower = entry.getKey().toLowerCase(Locale.ROOT);
            if (SKIP_RESPONSE_HEADERS.contains(lower)) {
                continue;
            }
            for (String value : entry.getValue()) {
                response.addHeader(entry.getKey(), "location".equals(lower) ? rewriteLocation(value) : value);
            }
        }
    }

    /** Grafana 产生的站内跳转统一仍走 BFF 代理前缀，避免跳到平台前端根路径。 */
    private String rewriteLocation(String location) {
        if (location == null || location.isBlank()) {
            return location;
        }
        String grafanaBase = grafanaBase();
        if (location.startsWith(grafanaBase)) {
            return PROXY_PREFIX + location.substring(grafanaBase.length());
        }
        if (location.startsWith("/") && !location.startsWith(PROXY_PREFIX + "/") && !location.equals(PROXY_PREFIX)) {
            return PROXY_PREFIX + location;
        }
        return location;
    }

    private boolean ping(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(properties.getHealthTimeout())
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() >= 200 && response.statusCode() < 400;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private String grafanaBase() {
        return trimTrailingSlash(properties.getGrafanaBaseUrl());
    }

    private String prometheusBase() {
        return trimTrailingSlash(properties.getPrometheusBaseUrl());
    }

    private String proxyEmail() {
        return properties.getGrafanaProxyUser() + "@aolo.local";
    }

    private static String trimTrailingSlash(String value) {
        String base = value == null ? "" : value.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private static String stateLabel(String state) {
        return switch (state) {
            case "firing", "active" -> "告警中";
            case "suppressed" -> "已抑制";
            case "pending" -> "待确认";
            default -> "待处理";
        };
    }

    private static String severityLabel(String severity) {
        return switch (severity) {
            case "critical" -> "严重";
            case "warning" -> "警告";
            case "info" -> "提示";
            default -> "提示";
        };
    }

    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        byte[] body = ("{\"code\":" + status + ",\"msg\":\"" + message + "\",\"data\":null}")
                .getBytes(StandardCharsets.UTF_8);
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }
}
