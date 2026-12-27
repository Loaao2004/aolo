package com.aolo.agent.provider;

/**
 * 厂商健康度快照：成功/失败计数、连续失败次数、成功调用平均耗时与熔断冷却状态。
 */
public record ProviderHealth(long successCount, long failureCount, int consecutiveFailures, long avgLatencyMs,
                             boolean breakerOpen, long cooldownRemainingMs, String lastError, String lastErrorAt) {

    public static ProviderHealth empty() {
        return new ProviderHealth(0, 0, 0, 0, false, 0, null, null);
    }
}
