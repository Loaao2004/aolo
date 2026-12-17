package com.aolo.notify.account;

import com.aolo.notify.web.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Phase 3.3：通知服务访问账户域内部 API（不再直读业务库 merchant_user / merchant / platform_* 表）。
 * 口径与拆分前只读 SQL / 单体 MerchantAccessService、PlatformRbacService 一致。
 */
@Slf4j
@Component
public class AccountInternalClient {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    private final ObjectMapper objectMapper;
    private final String baseUrl;

    public AccountInternalClient(ObjectMapper objectMapper,
                                 @Value("${aolo.account-service.base-url:http://127.0.0.1:8084}") String baseUrl) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /**
     * 校验商家账号/商家主体可用并返回 merchantId；账户域业务码（401/403）与文案原样透传。
     */
    public Long requireActiveMerchantId(Long merchantUserId) {
        JsonNode data = get("/internal/account/merchant-users/" + merchantUserId);
        if (data == null || data.isNull() || !data.hasNonNull("merchantId")) {
            throw new BizException(401, "未登录或 Token 失效");
        }
        return data.get("merchantId").asLong();
    }

    /**
     * 平台接口权限校验：调用账户域 RBAC 权限查询内部 API；失败时按无权限处理（fail-closed）。
     */
    public boolean hasPermission(Long userId, String permission) {
        if (userId == null || permission == null) {
            return false;
        }
        try {
            JsonNode data = get("/internal/account/platform/users/" + userId + "/permissions");
            if (data == null || !data.isArray()) {
                return false;
            }
            for (JsonNode node : data) {
                if (permission.equals(node.asText())) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            log.warn("查询平台权限失败: userId={}, err={}", userId, e.getMessage());
            return false;
        }
    }

    private JsonNode get(String path) {
        HttpResponse<String> response;
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Accept", "application/json")
                    .GET();
            String traceId = MDC.get("traceId");
            if (traceId != null && !traceId.isBlank()) {
                builder.header("X-Trace-Id", traceId);
            }
            response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(500, "账户服务调用被中断");
        } catch (Exception e) {
            log.warn("调用账户服务失败: path={}, err={}", path, e.toString());
            throw new BizException(500, "账户服务暂不可用");
        }
        try {
            JsonNode root = response.body() == null || response.body().isBlank()
                    ? null : objectMapper.readTree(response.body());
            if (root != null && root.has("code")) {
                int code = root.path("code").asInt();
                if (code != 200) {
                    throw new BizException(code, root.path("msg").asText(""));
                }
                return root.get("data");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("解析账户服务响应失败: path={}, err={}", path, e.getMessage());
        }
        throw new BizException(500, "账户服务响应异常");
    }
}
