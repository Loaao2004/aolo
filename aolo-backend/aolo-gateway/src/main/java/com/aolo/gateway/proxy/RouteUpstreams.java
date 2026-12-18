package com.aolo.gateway.proxy;

import java.util.List;

/**
 * Phase 4.2：单个路由的上游池（静态回退池 + Nacos 发现池）。
 * <ul>
 *   <li>静态池：由 aolo.gateway.*-uri（AOLO_GATEWAY_*_URI）构造，口径与 Phase 4.1 完全一致；</li>
 *   <li>发现池：Nacos 返回健康实例（http://ip:port）时优先使用；</li>
 *   <li>回退：发现未启用 / 无健康实例 / Nacos 异常时发现池为空，自动使用静态池；</li>
 *   <li>发现列表未变化时不重建池，保持轮询游标。</li>
 * </ul>
 */
public class RouteUpstreams {

    private final UpstreamPool staticPool;
    private volatile UpstreamPool discoveredPool;

    public RouteUpstreams(List<String> configured, String fallback) {
        this.staticPool = new UpstreamPool(configured, fallback);
    }

    /** 当前生效的上游池：Nacos 发现实例非空优先，否则静态回退。 */
    public UpstreamPool current() {
        UpstreamPool discovered = discoveredPool;
        return discovered != null ? discovered : staticPool;
    }

    /**
     * 更新 Nacos 发现实例（空列表表示回退静态地址）。
     *
     * @return 生效上游是否发生变化
     */
    public synchronized boolean updateDiscovered(List<String> uris) {
        if (uris == null || uris.isEmpty()) {
            if (discoveredPool == null) {
                return false;
            }
            discoveredPool = null;
            return true;
        }
        UpstreamPool next = new UpstreamPool(uris, uris.get(0));
        UpstreamPool previous = discoveredPool;
        if (previous != null && previous.upstreams().equals(next.upstreams())) {
            return false;
        }
        discoveredPool = next;
        return true;
    }

    /** 当前是否正在使用 Nacos 发现实例。 */
    public boolean usingDiscovered() {
        return discoveredPool != null;
    }

    /** 静态回退池（只读用途：测试/诊断）。 */
    public UpstreamPool staticPool() {
        return staticPool;
    }
}
