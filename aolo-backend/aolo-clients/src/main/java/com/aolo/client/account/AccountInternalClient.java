package com.aolo.client.account;

import com.aolo.common.cache.CacheKeys;
import com.aolo.common.cache.CacheService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.client.account.dto.AccountAddress;
import com.aolo.client.account.dto.AccountMember;
import com.aolo.client.account.dto.AccountMerchant;
import com.aolo.client.account.dto.AccountMerchantUser;
import com.aolo.client.account.dto.AccountStore;
import com.aolo.client.account.dto.AuditHistoryRecordCommand;
import com.aolo.client.account.dto.PlatformAuditCommand;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Phase 3.3：账户服务内部 API 客户端（aolo-integration）。
 * - 访问状态/权限/身份校验（商家可用、RBAC 权限、角色）直连账户服务，保证禁用/改权即时生效；
 * - 展示类只读查询（商家名称、买家昵称、店铺信息）使用 Redis 短缓存（5s），店铺/商家变更时由账户域
 *   CatalogCacheService 按前缀失效（CacheKeys.ACCOUNT_CLIENT_PREFIX）。
 * 返回业务码非 200 时抛出同码 BizException，保持拆分前错误码/文案与 HTTP 语义不变。
 */
@Slf4j
@Component
public class AccountInternalClient {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration CACHE_TTL = Duration.ofSeconds(5);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    private final ObjectMapper objectMapper;
    private final CacheService cacheService;
    private final String baseUrl;

    public AccountInternalClient(ObjectMapper objectMapper,
                                 CacheService cacheService,
                                 @Value("${aolo.account-service.base-url:http://127.0.0.1:8084}") String baseUrl) {
        this.objectMapper = objectMapper;
        this.cacheService = cacheService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    // ------------------------------------------------------------
    // 商家访问 / 商家信息
    // ------------------------------------------------------------

    public AccountMerchantUser requireActiveMerchantUser(Long merchantUserId) {
        return convert(get("/internal/account/merchant-users/" + merchantUserId), AccountMerchantUser.class);
    }

    public boolean isApprovedMerchant(Long merchantId) {
        Boolean approved = convert(get("/internal/account/merchants/" + merchantId + "/approved"), Boolean.class);
        return Boolean.TRUE.equals(approved);
    }

    public AccountMerchant findMerchant(Long merchantId) {
        if (merchantId == null) {
            return null;
        }
        String key = CacheKeys.accountClient("merchant:" + merchantId);
        AccountMerchant cached = cacheGet(key, AccountMerchant.class);
        if (cached != null) {
            return cached;
        }
        AccountMerchant merchant = convert(get("/internal/account/merchants/" + merchantId), AccountMerchant.class);
        if (merchant != null) {
            cachePut(key, merchant);
        }
        return merchant;
    }

    public Map<Long, String> merchantNames(Collection<Long> merchantIds) {
        if (merchantIds == null || merchantIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> result = new LinkedHashMap<>();
        List<Long> missing = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(merchantIds)) {
            if (id == null) {
                continue;
            }
            String cached = cacheGet(CacheKeys.accountClient("merchant-name:" + id), String.class);
            if (cached != null) {
                result.put(id, cached);
            } else {
                missing.add(id);
            }
        }
        if (!missing.isEmpty()) {
            List<AccountMerchant> rows = convertList(post("/internal/account/merchants/names", missing),
                    AccountMerchant.class);
            for (AccountMerchant merchant : rows) {
                if (merchant == null || merchant.getId() == null) {
                    continue;
                }
                result.put(merchant.getId(), merchant.getMerchantName());
                cachePut(CacheKeys.accountClient("merchant-name:" + merchant.getId()), merchant.getMerchantName());
            }
        }
        return result;
    }

    // ------------------------------------------------------------
    // 买家 / 收货地址
    // ------------------------------------------------------------

    public Map<Long, AccountMember> findMembers(Collection<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, AccountMember> result = new LinkedHashMap<>();
        List<Long> missing = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(memberIds)) {
            if (id == null) {
                continue;
            }
            AccountMember cached = cacheGet(CacheKeys.accountClient("member:" + id), AccountMember.class);
            if (cached != null) {
                result.put(id, cached);
            } else {
                missing.add(id);
            }
        }
        if (!missing.isEmpty()) {
            List<AccountMember> rows = convertList(post("/internal/account/members/batch", missing),
                    AccountMember.class);
            for (AccountMember member : rows) {
                if (member == null || member.getId() == null) {
                    continue;
                }
                result.put(member.getId(), member);
                cachePut(CacheKeys.accountClient("member:" + member.getId()), member);
            }
        }
        return result;
    }

    public List<AccountAddress> listAddresses(Long memberId) {
        return convertList(get("/internal/account/members/" + memberId + "/addresses"), AccountAddress.class);
    }

    public AccountAddress resolveAddress(Long memberId, Long addressId) {
        String path = "/internal/account/members/" + memberId + "/addresses/resolve"
                + (addressId == null ? "" : "?addressId=" + addressId);
        return convert(get(path), AccountAddress.class);
    }

    // ------------------------------------------------------------
    // 店铺
    // ------------------------------------------------------------

    public AccountStore findStore(Long storeId) {
        if (storeId == null) {
            return null;
        }
        String key = CacheKeys.accountClient("store:" + storeId);
        AccountStore cached = cacheGet(key, AccountStore.class);
        if (cached != null) {
            return cached;
        }
        AccountStore store = convert(get("/internal/account/stores/" + storeId), AccountStore.class);
        if (store != null) {
            cachePut(key, store);
        }
        return store;
    }

    public Map<Long, AccountStore> findStores(Collection<Long> storeIds) {
        if (storeIds == null || storeIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, AccountStore> result = new LinkedHashMap<>();
        List<Long> missing = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(storeIds)) {
            if (id == null) {
                continue;
            }
            AccountStore cached = cacheGet(CacheKeys.accountClient("store:" + id), AccountStore.class);
            if (cached != null) {
                result.put(id, cached);
            } else {
                missing.add(id);
            }
        }
        if (!missing.isEmpty()) {
            List<AccountStore> rows = convertList(post("/internal/account/stores/batch", missing), AccountStore.class);
            for (AccountStore store : rows) {
                if (store == null || store.getId() == null) {
                    continue;
                }
                result.put(store.getId(), store);
                cachePut(CacheKeys.accountClient("store:" + store.getId()), store);
            }
        }
        return result;
    }

    public AccountStore findStoreByMerchantId(Long merchantId) {
        if (merchantId == null) {
            return null;
        }
        String key = CacheKeys.accountClient("store:by-merchant:" + merchantId);
        AccountStore cached = cacheGet(key, AccountStore.class);
        if (cached != null) {
            return cached;
        }
        AccountStore store = convert(get("/internal/account/stores/by-merchant/" + merchantId), AccountStore.class);
        if (store != null) {
            cachePut(key, store);
        }
        return store;
    }

    public List<AccountStore> listOpenApprovedStores() {
        String key = CacheKeys.accountClient("stores:open-approved");
        List<AccountStore> cached = cacheGet(key, new TypeReference<List<AccountStore>>() {
        });
        if (cached != null) {
            return cached;
        }
        List<AccountStore> stores = convertList(get("/internal/account/stores/open-approved"), AccountStore.class);
        cachePut(key, stores);
        return stores;
    }

    public List<AccountStore> searchOpenApprovedStores(String keyword, int limit) {
        String normalizedKeyword = keyword == null ? "" : keyword;
        String key = CacheKeys.accountClient("stores:search:" + limit + ":"
                + Integer.toHexString(normalizedKeyword.hashCode()));
        List<AccountStore> cached = cacheGet(key, new TypeReference<List<AccountStore>>() {
        });
        if (cached != null) {
            return cached;
        }
        String query = "?limit=" + limit + "&keyword="
                + URLEncoder.encode(normalizedKeyword, StandardCharsets.UTF_8);
        List<AccountStore> stores = convertList(get("/internal/account/stores/search" + query), AccountStore.class);
        cachePut(key, stores);
        return stores;
    }

    // ------------------------------------------------------------
    // 权限 / 角色 / 审计
    // ------------------------------------------------------------

    public List<String> platformPermissions(Long userId) {
        return convertStringList(get("/internal/account/platform/users/" + userId + "/permissions"));
    }

    public List<String> platformRoles(Long userId) {
        return convertStringList(get("/internal/account/platform/users/" + userId + "/roles"));
    }

    public List<String> merchantPermissions(Long merchantUserId) {
        return convertStringList(get("/internal/account/merchant-users/" + merchantUserId + "/permissions"));
    }

    public List<String> merchantRoles(Long merchantUserId) {
        return convertStringList(get("/internal/account/merchant-users/" + merchantUserId + "/roles"));
    }

    /** Phase 3.6：启用中的平台账号 ID 列表（交易域平台通知收件人，替代直读 platform_user 表）。 */
    public List<Long> activePlatformUserIds() {
        return convertLongList(get("/internal/account/platform/users/active-ids"));
    }

    public void recordAuditHistory(AuditHistoryRecordCommand command) {
        post("/internal/account/audit-history", command);
    }

    public void savePlatformAudit(PlatformAuditCommand command) {
        post("/internal/account/platform/audit-logs", command);
    }

    // ------------------------------------------------------------
    // HTTP / JSON / Cache 基础设施
    // ------------------------------------------------------------

    private JsonNode get(String path) {
        return exchange("GET", path, null);
    }

    private JsonNode post(String path, Object body) {
        return exchange("POST", path, body);
    }

    private JsonNode exchange(String method, String path, Object body) {
        try {
            String payload = body == null ? null : objectMapper.writeValueAsString(body);
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Accept", "application/json")
                    .method(method, payload == null
                            ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8));
            if (payload != null) {
                builder.header("Content-Type", "application/json");
            }
            String traceId = MDC.get("traceId");
            if (traceId != null && !traceId.isBlank()) {
                builder.header("X-Trace-Id", traceId);
            }
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode root = response.body() == null || response.body().isBlank()
                    ? null : objectMapper.readTree(response.body());
            if (root != null && root.has("code")) {
                int code = root.path("code").asInt();
                if (code != 200) {
                    throw new BizException(code, root.path("msg").asText(""));
                }
                return root.get("data");
            }
            log.warn("账户服务响应异常: {} {} HTTP {}", method, path, response.statusCode());
            throw new BizException(ErrorCode.SERVER_ERROR, "账户服务响应异常");
        } catch (BizException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.SERVER_ERROR, "账户服务调用被中断");
        } catch (Exception e) {
            log.warn("调用账户服务失败: {} {} ({})", method, path, e.toString());
            throw new BizException(ErrorCode.SERVER_ERROR, "账户服务暂不可用");
        }
    }

    private <T> T convert(JsonNode data, Class<T> type) {
        if (data == null || data.isNull()) {
            return null;
        }
        try {
            return objectMapper.treeToValue(data, type);
        } catch (Exception e) {
            log.warn("解析账户服务响应失败: type={}, err={}", type.getSimpleName(), e.getMessage());
            throw new BizException(ErrorCode.SERVER_ERROR, "账户服务响应解析失败");
        }
    }

    private <T> List<T> convertList(JsonNode data, Class<T> elementType) {
        if (data == null || data.isNull() || !data.isArray()) {
            return List.of();
        }
        List<T> list = new ArrayList<>();
        for (JsonNode node : data) {
            list.add(convert(node, elementType));
        }
        return list;
    }

    private List<String> convertStringList(JsonNode data) {
        if (data == null || data.isNull() || !data.isArray()) {
            return List.of();
        }
        List<String> list = new ArrayList<>();
        for (JsonNode node : data) {
            list.add(node.asText());
        }
        return list;
    }

    private List<Long> convertLongList(JsonNode data) {
        if (data == null || data.isNull() || !data.isArray()) {
            return List.of();
        }
        List<Long> list = new ArrayList<>();
        for (JsonNode node : data) {
            list.add(node.asLong());
        }
        return list;
    }

    private <T> T cacheGet(String key, Class<T> type) {
        try {
            Object value = cacheService.get(key);
            if (value == null) {
                return null;
            }
            return objectMapper.convertValue(value, type);
        } catch (Exception e) {
            log.debug("读取账户客户端缓存失败: key={}, err={}", key, e.getMessage());
            return null;
        }
    }

    private <T> T cacheGet(String key, TypeReference<T> type) {
        try {
            Object value = cacheService.get(key);
            if (value == null) {
                return null;
            }
            return objectMapper.convertValue(value, type);
        } catch (Exception e) {
            log.debug("读取账户客户端缓存失败: key={}, err={}", key, e.getMessage());
            return null;
        }
    }

    private void cachePut(String key, Object value) {
        if (value == null) {
            return;
        }
        try {
            cacheService.put(key, value, CACHE_TTL);
        } catch (Exception e) {
            log.debug("写入账户客户端缓存失败: key={}, err={}", key, e.getMessage());
        }
    }
}
