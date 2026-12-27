package com.aolo.gateway.proxy;

import com.aolo.gateway.auth.GatewayTraceFilter;
import com.aolo.gateway.config.GatewayProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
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
 *
 * 多实例：每个路由可配置多上游，按请求轮询；仅当连接失败/连接超时（请求未发出）时切换到下一上游重试，
 * 读超时与上游业务响应不重放（避免非幂等请求重复执行）。
 */
@Slf4j
@RestController
public class GatewayProxyController {

    private static final Set<String> SKIP_REQUEST_HEADERS = Set.of(
            "host", "content-length", "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "expect", "accept-encoding",
            "x-forwarded-for", "x-real-ip", "x-forwarded-proto", "x-forwarded-host", "x-trace-id");

    private static final Set<String> SKIP_RESPONSE_HEADERS = Set.of(
            "content-length", "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "date", "x-trace-id");

    private final GatewayProperties properties;
    private final GatewayRouter router;
    private final MeterRegistry meterRegistry;
    private final UpstreamRegistry upstreamRegistry;
    private final Map<GatewayRouter.Route, Timer> proxyTimers;
    private final HttpClient httpClient;

    public GatewayProxyController(GatewayProperties properties, GatewayRouter router, MeterRegistry meterRegistry,
                                  UpstreamRegistry upstreamRegistry) {
        this.properties = properties;
        this.router = router;
        this.meterRegistry = meterRegistry;
        this.upstreamRegistry = upstreamRegistry;
        // 转发耗时按路由建 Timer 并开启直方图（publishPercentileHistogram），Prometheus 侧可算 P95/P99（aolo_gateway_proxy_duration_seconds_bucket）
        this.proxyTimers = Map.of(
                GatewayRouter.Route.ACCOUNT, Timer.builder("aolo.gateway.proxy.duration")
                        .tag("route", GatewayRouter.Route.ACCOUNT.tag())
                        .publishPercentileHistogram()
                        .register(meterRegistry),
                GatewayRouter.Route.TRADE, Timer.builder("aolo.gateway.proxy.duration")
                        .tag("route", GatewayRouter.Route.TRADE.tag())
                        .publishPercentileHistogram()
                        .register(meterRegistry),
                GatewayRouter.Route.PRODUCT, Timer.builder("aolo.gateway.proxy.duration")
                        .tag("route", GatewayRouter.Route.PRODUCT.tag())
                        .publishPercentileHistogram()
                        .register(meterRegistry),
                GatewayRouter.Route.BACKEND, Timer.builder("aolo.gateway.proxy.duration")
                        .tag("route", GatewayRouter.Route.BACKEND.tag())
                        .publishPercentileHistogram()
                        .register(meterRegistry),
                GatewayRouter.Route.NOTIFY, Timer.builder("aolo.gateway.proxy.duration")
                        .tag("route", GatewayRouter.Route.NOTIFY.tag())
                        .publishPercentileHistogram()
                        .register(meterRegistry),
                GatewayRouter.Route.AGENT, Timer.builder("aolo.gateway.proxy.duration")
                        .tag("route", GatewayRouter.Route.AGENT.tag())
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
        String traceId = GatewayTraceFilter.traceId(request);
        response.setHeader(GatewayTraceFilter.TRACE_HEADER, traceId);
        GatewayRouter.Route route = router.route(path);
        // Phase 4.2：优先使用 Nacos 发现实例快照池，发现为空/异常时由 RouteUpstreams 自动回退静态上游池
        UpstreamPool pool = upstreamRegistry.current(route);
        String query = request.getQueryString();
        String querySuffix = query == null || query.isEmpty() ? "" : "?" + query;

        long startNanos = System.nanoTime();
        int status = HttpServletResponse.SC_BAD_GATEWAY;
        int upstreamIndex = pool.nextIndex();
        try {
            byte[] requestBody = request.getInputStream().readAllBytes();
            List<String[]> headers = collectForwardHeaders(request, traceId);
            int startIndex = upstreamIndex;
            int attempts = pool.size();
            for (int attempt = 0; attempt < attempts; attempt++) {
                upstreamIndex = (startIndex + attempt) % attempts;
                String target = pool.uri(upstreamIndex) + path + querySuffix;
                HttpRequest httpRequest = buildRequest(target, method, requestBody, headers);
                try {
                    HttpResponse<InputStream> upstream = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
                    status = upstream.statusCode();
                    writeUpstreamResponse(upstream, response);
                    return;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    status = HttpServletResponse.SC_BAD_GATEWAY;
                    writeError(response, status, "网关转发被中断");
                    return;
                } catch (HttpConnectTimeoutException e) {
                    if (attempt < attempts - 1) {
                        recordFailover(route, method, path, target, e);
                        continue;
                    }
                    log.warn("网关转发超时: {} {} -> {}", method, path, target);
                    status = HttpServletResponse.SC_GATEWAY_TIMEOUT;
                    writeError(response, status, "网关转发超时");
                    return;
                } catch (HttpTimeoutException e) {
                    // 连接已建立后的读超时：请求可能已被下游处理，不切换重试，避免非幂等重复执行
                    log.warn("网关转发超时: {} {} -> {}", method, path, target);
                    status = HttpServletResponse.SC_GATEWAY_TIMEOUT;
                    writeError(response, status, "网关转发超时");
                    return;
                } catch (IOException e) {
                    if (response.isCommitted()) {
                        log.debug("流式响应已开始，忽略后续中断: {} {} -> {} ({})", method, path, target, e.toString());
                        return;
                    }
                    if (attempt < attempts - 1 && isConnectFailure(e)) {
                        recordFailover(route, method, path, target, e);
                        continue;
                    }
                    log.warn("网关转发失败: {} {} -> {} ({})", method, path, target, e.toString());
                    status = HttpServletResponse.SC_BAD_GATEWAY;
                    writeError(response, status, "网关转发失败：服务暂不可用");
                    return;
                }
            }
            status = HttpServletResponse.SC_BAD_GATEWAY;
            writeError(response, status, "网关转发失败：服务暂不可用");
        } finally {
            String upstreamTag = pool.label(upstreamIndex);
            meterRegistry.counter("aolo.gateway.requests",
                    "route", route.tag(), "upstream", upstreamTag, "status", String.valueOf(status)).increment();
            proxyTimers.get(route).record(Duration.ofNanos(System.nanoTime() - startNanos));
            if (log.isDebugEnabled()) {
                log.debug("网关转发: {} {} -> {}@{} [{}]", method, path, route.tag(), upstreamTag, status);
            }
        }
    }

    private List<String[]> collectForwardHeaders(HttpServletRequest request, String traceId) {
        List<String[]> headers = new ArrayList<>();
        Enumeration<String> headerNames = request.getHeaderNames();
        while (headerNames != null && headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            if (SKIP_REQUEST_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                continue;
            }
            Enumeration<String> values = request.getHeaders(name);
            while (values != null && values.hasMoreElements()) {
                headers.add(new String[]{name, values.nextElement()});
            }
        }
        String remoteAddr = request.getRemoteAddr();
        String forwardedFor = request.getHeader("X-Forwarded-For");
        headers.add(new String[]{"X-Forwarded-For",
                forwardedFor == null || forwardedFor.isBlank() ? remoteAddr : forwardedFor + ", " + remoteAddr});
        headers.add(new String[]{"X-Real-IP", remoteAddr});
        headers.add(new String[]{"X-Forwarded-Proto", request.getScheme()});
        String host = request.getHeader("Host");
        if (host != null && !host.isBlank()) {
            headers.add(new String[]{"X-Forwarded-Host", host});
        }
        headers.add(new String[]{GatewayTraceFilter.TRACE_HEADER, traceId});
        return headers;
    }

    private HttpRequest buildRequest(String target, String method, byte[] body, List<String[]> headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(target))
                .timeout(properties.getRequestTimeout())
                .method(method, body.length == 0
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofByteArray(body));
        for (String[] header : headers) {
            builder.header(header[0], header[1]);
        }
        return builder.build();
    }

    /**
     * 写回上游响应：SSE（text/event-stream）按输入流分块透传并 flush，其余仍整包缓冲写回。
     */
    private void writeUpstreamResponse(HttpResponse<InputStream> upstream, HttpServletResponse response) throws IOException {
        String contentType = upstream.headers().firstValue("content-type").orElse("");
        if (contentType.toLowerCase(Locale.ROOT).startsWith("text/event-stream")) {
            copyResponseHeaders(upstream, response);
            response.setStatus(upstream.statusCode());
            response.setHeader("Cache-Control", "no-cache");
            response.setHeader("X-Accel-Buffering", "no");
            try (InputStream in = upstream.body()) {
                OutputStream out = response.getOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    out.flush();
                }
            }
            return;
        }
        byte[] responseBody;
        try (InputStream in = upstream.body()) {
            responseBody = in.readAllBytes();
        }
        copyResponseHeaders(upstream, response);
        response.setStatus(upstream.statusCode());
        if (responseBody.length > 0) {
            response.setContentLength(responseBody.length);
            response.getOutputStream().write(responseBody);
        }
    }

    private void copyResponseHeaders(HttpResponse<?> upstream, HttpServletResponse response) {
        for (Map.Entry<String, List<String>> entry : upstream.headers().map().entrySet()) {
            if (SKIP_RESPONSE_HEADERS.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                continue;
            }
            for (String value : entry.getValue()) {
                response.addHeader(entry.getKey(), value);
            }
        }
    }

    private void recordFailover(GatewayRouter.Route route, String method, String path, String target, Exception e) {
        meterRegistry.counter("aolo.gateway.failover", "route", route.tag()).increment();
        log.warn("网关上游不可用，切换下一实例: {} {} -> {} ({})", method, path, target, e.toString());
    }

    /** 连接未建立类失败（请求未发出，可安全切换下一上游重试）。 */
    private static boolean isConnectFailure(Throwable error) {
        Throwable current = error;
        int depth = 0;
        while (current != null && depth++ < 8) {
            if (current instanceof ConnectException
                    || current instanceof NoRouteToHostException
                    || current instanceof UnknownHostException
                    || current instanceof HttpConnectTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        byte[] body = ("{\"code\":" + status + ",\"msg\":\"" + message + "\",\"data\":null}")
                .getBytes(StandardCharsets.UTF_8);
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }
}
