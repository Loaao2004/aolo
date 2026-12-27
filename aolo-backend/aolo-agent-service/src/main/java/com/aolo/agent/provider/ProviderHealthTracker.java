package com.aolo.agent.provider;

/**
 * 厂商健康度与熔断追踪：记录调用成功/失败；连续失败达到阈值后进入冷却期，冷却期内路由跳过该厂商。
 */
public interface ProviderHealthTracker {

    /** 记录一次成功调用（累加成功计数与耗时，重置连续失败并解除熔断）。 */
    void recordSuccess(long providerId, long latencyMs);

    /** 记录一次失败调用；返回 true 表示本次失败触发了熔断（进入冷却期）。 */
    boolean recordFailure(long providerId, long latencyMs, String reason);

    /** 当前是否处于熔断冷却期（冷却期内不参与分流）。 */
    boolean isOpen(long providerId);

    /** 读取厂商健康度快照。 */
    ProviderHealth health(long providerId);

    /** 清除健康度与熔断状态（厂商配置变更、启停或删除时调用）。 */
    void reset(long providerId);
}
