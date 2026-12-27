package com.aolo.agent.provider;

/**
 * 厂商在途请求计数（用于负载感知分流）。
 */
public interface ProviderLoadTracker {

    /** 选中调用前 +1，返回计数后的值。 */
    int increment(long providerId);

    /** 请求结束（含异常）后 -1。 */
    void decrement(long providerId);

    /** 当前在途请求数。 */
    int current(long providerId);
}
