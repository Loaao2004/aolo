package com.aolo.client.product;

import com.aolo.client.product.dto.ProductDto;
import com.aolo.client.product.dto.SkuDto;
import com.aolo.common.cache.CacheKeys;
import com.aolo.common.cache.CacheService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.fasterxml.jackson.core.type.TypeReference;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Phase 3.4：商品服务内部 API 客户端（库存原子操作 + 商品/规格/隐藏分类查询）。
 * - 库存原子操作（lock/release/confirm/restore）与商家可用/审核状态一样直连商品服务，保证并发扣减实时权威；
 * - 展示/下单校验用的商品/规格/隐藏分类只读查询使用 Redis 短缓存（5s），商品/分类/店铺/商家变更时由
 *   商品服务 CatalogCacheService 按前缀失效（CacheKeys.PRODUCT_CLIENT_PREFIX）。
 * 返回业务码非 200 时抛出同码 BizException，口径与拆分前一致。
 */
@Slf4j
@Component
public class ProductInternalClient {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration CACHE_TTL = Duration.ofSeconds(5);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    private final ObjectMapper objectMapper;
    private final CacheService cacheService;
    private final String baseUrl;

    public ProductInternalClient(ObjectMapper objectMapper,
                                 CacheService cacheService,
                                 @Value("${aolo.product-service.base-url:http://127.0.0.1:8085}") String baseUrl) {
        this.objectMapper = objectMapper;
        this.cacheService = cacheService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    // ------------------------------------------------------------
    // 库存原子操作（返回值语义同 product_sku 原子 SQL：影响行数）
    // ------------------------------------------------------------

    public int lockStock(Long skuId, int quantity) {
        return inventory("lock", skuId, quantity);
    }

    public int releaseStock(Long skuId, int quantity) {
        return inventory("release", skuId, quantity);
    }

    public int confirmStock(Long skuId, int quantity) {
        return inventory("confirm", skuId, quantity);
    }

    public int restoreStock(Long skuId, int quantity) {
        return inventory("restore", skuId, quantity);
    }

    private int inventory(String action, Long skuId, int quantity) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("skuId", skuId);
        body.put("quantity", quantity);
        Integer affected = convert(post("/internal/product/inventory/" + action, body), Integer.class);
        return affected == null ? 0 : affected;
    }

    // ------------------------------------------------------------
    // 商品 / 规格 / 隐藏分类
    // ------------------------------------------------------------

    public ProductDto findProduct(Long productId) {
        if (productId == null) {
            return null;
        }
        String key = CacheKeys.productClient("product:" + productId);
        ProductDto cached = cacheGet(key, ProductDto.class);
        if (cached != null) {
            return cached;
        }
        ProductDto product = convert(get("/internal/product/products/" + productId), ProductDto.class);
        if (product != null) {
            cachePut(key, product);
        }
        return product;
    }

    public Map<Long, ProductDto> findProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = normalizeIds(productIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, ProductDto> result = new LinkedHashMap<>();
        List<Long> missing = new ArrayList<>();
        for (Long id : ids) {
            ProductDto cached = cacheGet(CacheKeys.productClient("product:" + id), ProductDto.class);
            if (cached != null) {
                result.put(id, cached);
            } else {
                missing.add(id);
            }
        }
        if (!missing.isEmpty()) {
            for (ProductDto product : convertList(post("/internal/product/products/batch", missing), ProductDto.class)) {
                if (product != null && product.getId() != null) {
                    result.put(product.getId(), product);
                    cachePut(CacheKeys.productClient("product:" + product.getId()), product);
                }
            }
        }
        return result;
    }

    public SkuDto findSku(Long skuId) {
        if (skuId == null) {
            return null;
        }
        String key = CacheKeys.productClient("sku:" + skuId);
        SkuDto cached = cacheGet(key, SkuDto.class);
        if (cached != null) {
            return cached;
        }
        SkuDto sku = convert(get("/internal/product/skus/" + skuId), SkuDto.class);
        if (sku != null) {
            cachePut(key, sku);
        }
        return sku;
    }

    public Map<Long, SkuDto> findSkus(Collection<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = normalizeIds(skuIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, SkuDto> result = new LinkedHashMap<>();
        List<Long> missing = new ArrayList<>();
        for (Long id : ids) {
            SkuDto cached = cacheGet(CacheKeys.productClient("sku:" + id), SkuDto.class);
            if (cached != null) {
                result.put(id, cached);
            } else {
                missing.add(id);
            }
        }
        if (!missing.isEmpty()) {
            for (SkuDto sku : convertList(post("/internal/product/skus/batch", missing), SkuDto.class)) {
                if (sku != null && sku.getId() != null) {
                    result.put(sku.getId(), sku);
                    cachePut(CacheKeys.productClient("sku:" + sku.getId()), sku);
                }
            }
        }
        return result;
    }

    public java.util.Set<Long> hiddenCategoryIds() {
        String key = CacheKeys.productClient("hidden-categories");
        List<Long> cached = cacheGet(key, new TypeReference<List<Long>>() {
        });
        if (cached != null) {
            return new LinkedHashSet<>(cached);
        }
        JsonNode data = get("/internal/product/categories/hidden");
        java.util.Set<Long> result = new LinkedHashSet<>();
        if (data != null && data.isArray()) {
            for (JsonNode node : data) {
                if (node != null && !node.isNull()) {
                    result.add(node.asLong());
                }
            }
        }
        cachePut(key, new ArrayList<>(result));
        return result;
    }

    private <T> T cacheGet(String key, Class<T> type) {
        try {
            Object value = cacheService.get(key);
            if (value == null) {
                return null;
            }
            return objectMapper.convertValue(value, type);
        } catch (Exception e) {
            log.debug("读取商品客户端缓存失败: key={}, err={}", key, e.getMessage());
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
            log.debug("读取商品客户端缓存失败: key={}, err={}", key, e.getMessage());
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
            log.debug("写入商品客户端缓存失败: key={}, err={}", key, e.getMessage());
        }
    }

    private static List<Long> normalizeIds(Collection<Long> ids) {
        List<Long> result = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            if (id != null) {
                result.add(id);
            }
        }
        return result;
    }

    // ------------------------------------------------------------
    // HTTP / JSON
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
            log.warn("商品服务响应异常: {} {} HTTP {}", method, path, response.statusCode());
            throw new BizException(ErrorCode.SERVER_ERROR, "商品服务响应异常");
        } catch (BizException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.SERVER_ERROR, "商品服务调用被中断");
        } catch (Exception e) {
            log.warn("调用商品服务失败: {} {} ({})", method, path, e.toString());
            throw new BizException(ErrorCode.SERVER_ERROR, "商品服务暂不可用");
        }
    }

    private <T> T convert(JsonNode data, Class<T> type) {
        if (data == null || data.isNull()) {
            return null;
        }
        try {
            return objectMapper.treeToValue(data, type);
        } catch (Exception e) {
            log.warn("解析商品服务响应失败: type={}, err={}", type.getSimpleName(), e.getMessage());
            throw new BizException(ErrorCode.SERVER_ERROR, "商品服务响应解析失败");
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
}
