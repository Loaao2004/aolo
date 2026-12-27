package com.aolo.agent.provider;

import java.time.format.DateTimeFormatter;

/**
 * 平台端厂商列表视图：只返回掩码 Key，绝不返回密文/明文。
 */
public record ProviderView(Long id, String name, String baseUrl, String model, String apiKeyMask,
                           int weight, int timeoutMs, boolean enabled, int sortOrder, String updatedAt) {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static ProviderView from(Provider p) {
        String mask = p.getApiKeyLast4() == null || p.getApiKeyLast4().isEmpty() ? "****" : "****" + p.getApiKeyLast4();
        String updated = p.getUpdatedAt() == null ? null : p.getUpdatedAt().format(FMT);
        return new ProviderView(p.getId(), p.getName(), p.getBaseUrl(), p.getModel(), mask,
                p.getWeight(), p.getTimeoutMs(), p.isEnabled(), p.getSortOrder(), updated);
    }
}
