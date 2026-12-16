package com.aolo.gateway.proxy;

import com.aolo.gateway.config.GatewayProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 轻量 HTTP 反向代理（Spring MVC + JDK HttpClient，不引入 Spring Cloud Gateway，零额外中间件）。
 * 只转发 /api/**、/uploads/**、/demo/**；/actuator/** 由网关自身提供。
 * 请求/响应体按字节缓冲转发（本项目单请求上限 10MB，见 Nginx client_max_body_size），
 * 逐跳头（Connection/Transfer-Encoding 等）不透传，附加 X-Forwarded-* 便于下游取客户端信息。
 */
@Slf4j
@RestController
public class GatewayProxyController {

    private static final Set<String> SKIP_REQUEST_HEADERS = Set.of(
            "host", "content-length", "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "expect", "accept-encoding");

    private static final Set<String> SKIP_RESPONSE_HEADERS = Set.of(
            "content-length", "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "date");

    private final GatewayProperties properties;
    private final GatewayRouter router;
    private final MeterRegistry meterRegistry;
    private final Map<GatewayRouter.Route, Timer> proxyTimers;
    private final HttpClient httpClient;

    public GatewayProxyController(GatewayProperties properties, GatewayRouter router, MeterRegistry meterRegistry) {
        this.properties = properties;
        this.router = router;
        this.meterRegistry = meterRegistry;
        // 转发耗时按路由建 Timer 并开启直方图（publishPercentileHistogram），Prometheus 侧可算 P95/P99（aolo_gateway_proxy_duration_seconds_bucket）
        this.proxyTimers = Map.of(
                GatewayRouter.Route.BACKEND, Timer.builder("aolo.gateway.proxy.duration")
                        .tag("route", GatewayRouter.Route.BACKEND.tag())
                        .publishPercentileHistogram()
                        .register(meterRegistry),
                GatewayRouter.Route.NOTIFY, Timer.builder("aolo.gateway.proxy.duration")
                        .tag("route", GatewayRouter.Route.NOTIFY.tag())
                        .publishPercentileHistogram()
                        .register(meterRegistry));
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.getConnectTimeout())
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @RequestMapping({"/api/**", "/uploads/**", "/demo/**"})
    public void proxy(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getRequestURI();
        String method = request.getMethod();
        GatewayRouter.Route route = router.route(path);
        String baseUri = route == GatewayRouter.Route.NOTIFY ? properties.getNotifyUri() : properties.getBackendUri();
        String query = request.getQueryString();
        String target = stripTrailingSlash(baseUri) + path + (query == null || query.isEmpty() ? "" : "?" + query);

        long startNanos = System.nanoTime();
        int status = HttpServletResponse.SC_BAD_GATEWAY;
        try {
            byte[] requestBody = request.getInputStream().readAllBytes();
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(target))
                    .timeout(properties.getRequestTimeout())
                    .method(method, requestBody.length == 0
                            ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofByteArray(requestBody));

            Enumeration<String> headerNames = request.getHeaderNames();
            while (headerNames != null && headerNames.hasMoreElements()) {
                String name = headerNames.nextElement();
                if (SKIP_REQUEST_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                Enumeration<String> values = request.getHeaders(name);
                while (values != null && values.hasMoreElements()) {
                    builder.header(name, values.nextElement());
                }
            }
            String remoteAddr = request.getRemoteAddr();
            String forwardedFor = request.getHeader("X-Forwarded-For");
            builder.header("X-Forwarded-For",
                    forwardedFor == null || forwardedFor.isBlank() ? remoteAddr : forwardedFor + ", " + remoteAddr);
            builder.header("X-Real-IP", remoteAddr);
            builder.header("X-Forwarded-Proto", request.getScheme());
            String host = request.getHeader("Host");
            if (host != null && !host.isBlank()) {
                builder.header("X-Forwarded-Host", host);
            }

            HttpResponse<byte[]> upstream;
            try {
                upstream = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                status = HttpServletResponse.SC_BAD_GATEWAY;
                writeError(response, status, "网关转发被中断");
                return;
            } catch (HttpTimeoutException e) {
                log.warn("网关转发超时: {} {} -> {}", method, path, target);
                status = HttpServletResponse.SC_GATEWAY_TIMEOUT;
                writeError(response, status, "网关转发超时");
                return;
            } catch (IOException e) {
                log.warn("网关转发失败: {} {} -> {} ({})", method, path, target, e.toString());
                status = HttpServletResponse.SC_BAD_GATEWAY;
                writeError(response, status, "网关转发失败：服务暂不可用");
                return;
            }

            status = upstream.statusCode();
            for (Map.Entry<String, List<String>> entry : upstream.headers().map().entrySet()) {
                if (SKIP_RESPONSE_HEADERS.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                    continue;
                }
                for (String value : entry.getValue()) {
                    response.addHeader(entry.getKey(), value);
                }
            }
            response.setStatus(status);
            byte[] responseBody = upstream.body();
            if (responseBody != null && responseBody.length > 0) {
                response.setContentLength(responseBody.length);
                response.getOutputStream().write(responseBody);
            }
        } finally {
            meterRegistry.counter("aolo.gateway.requests",
                    "route", route.tag(), "status", String.valueOf(status)).increment();
            proxyTimers.get(route).record(Duration.ofNanos(System.nanoTime() - startNanos));
            if (log.isDebugEnabled()) {
                log.debug("网关转发: {} {} -> {} [{}]", method, path, route.tag(), status);
            }
        }
    }

    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        byte[] body = ("{\"code\":" + status + ",\"msg\":\"" + message + "\",\"data\":null}")
                .getBytes(StandardCharsets.UTF_8);
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }

    private static String stripTrailingSlash(String uri) {
        return uri.endsWith("/") ? uri.substring(0, uri.length() - 1) : uri;
    }
}
