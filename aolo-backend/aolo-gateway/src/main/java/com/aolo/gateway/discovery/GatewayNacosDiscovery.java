package com.aolo.gateway.discovery;

import com.aolo.gateway.proxy.GatewayRouter;
import com.aolo.gateway.proxy.UpstreamRegistry;
import com.alibaba.nacos.api.NacosFactory;
import com.alibaba.nacos.api.PropertyKeyConst;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicIntegerArray;

/**
 * Phase 4.2：网关 Nacos 服务发现。
 * 单线程 daemon 调度器每 refresh-interval（默认 5s）从 Nacos 拉取五个下游服务的健康实例并更新 UpstreamRegistry：
 * <ul>
 *   <li>有健康实例：网关优先按 Nacos 实例（http://ip:port）轮询转发，指标标签 upstream 为 ip:port；</li>
 *   <li>无实例 / Nacos 异常 / 该路由拉取失败：清空该路由发现池，自动回退 AOLO_GATEWAY_*_URI 静态上游；</li>
 *   <li>发现失败只降级不阻断：不把 Nacos 纳入网关健康检查，请求线程不直接访问 Nacos（仅读 volatile 快照池）。</li>
 * </ul>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "aolo.gateway.discovery", name = "enabled", havingValue = "true")
public class GatewayNacosDiscovery {

    private final GatewayDiscoveryProperties properties;
    private final UpstreamRegistry upstreamRegistry;
    private final AtomicIntegerArray discoveredCounts = new AtomicIntegerArray(GatewayRouter.Route.values().length);
    private final boolean[] errorStates = new boolean[GatewayRouter.Route.values().length];
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "nacos-discovery");
        thread.setDaemon(true);
        return thread;
    });

    private volatile NamingService namingService;

    public GatewayNacosDiscovery(GatewayDiscoveryProperties properties,
                                 UpstreamRegistry upstreamRegistry,
                                 MeterRegistry meterRegistry) {
        this.properties = properties;
        this.upstreamRegistry = upstreamRegistry;
        for (GatewayRouter.Route route : GatewayRouter.Route.values()) {
            Gauge.builder("aolo.gateway.discovered.instances", discoveredCounts,
                            counts -> counts.get(route.ordinal()))
                    .tag("route", route.tag())
                    .description("Nacos 发现到的健康实例数（0 表示该路由使用静态回退上游）")
                    .register(meterRegistry);
        }
    }

    @PostConstruct
    public void start() {
        long interval = Math.max(1000L, properties.getRefreshInterval() == null
                ? 5000L : properties.getRefreshInterval().toMillis());
        scheduler.scheduleWithFixedDelay(this::refreshSafely, 0, interval, TimeUnit.MILLISECONDS);
        log.info("Nacos 服务发现已启动: server={} group={} refresh={}ms",
                properties.getServerAddr(), properties.getGroup(), interval);
    }

    @PreDestroy
    public void stop() {
        scheduler.shutdownNow();
        closeClient();
    }

    private void refreshSafely() {
        try {
            NamingService naming = ensureClient();
            for (GatewayRouter.Route route : GatewayRouter.Route.values()) {
                refreshRoute(naming, route);
            }
        } catch (Exception e) {
            for (GatewayRouter.Route route : GatewayRouter.Route.values()) {
                boolean changed = fallback(route);
                if (changed) {
                    log.warn("Nacos 服务发现客户端不可用，路由 {} 回退静态上游: err={}", route.tag(), e.toString());
                }
            }
            closeClient();
        }
    }

    /** 刷新单个路由（包级可见便于单测用 mock NamingService 验证成功/失败回退逻辑）。 */
    void refreshRoute(NamingService naming, GatewayRouter.Route route) {
        String serviceName = serviceName(route);
        int ordinal = route.ordinal();
        try {
            List<Instance> instances = naming.selectInstances(serviceName, properties.getGroup(), true, true);
            List<String> uris = toUpstreamUris(instances);
            boolean changed = upstreamRegistry.updateDiscovered(route, uris);
            discoveredCounts.set(ordinal, uris.size());
            if (errorStates[ordinal]) {
                errorStates[ordinal] = false;
                log.info("Nacos 服务发现恢复: route={} service={} instances={}", route.tag(), serviceName, uris);
            }
            if (changed) {
                if (uris.isEmpty()) {
                    log.info("Nacos 未发现健康实例，路由 {} 回退静态上游 {}（service={}）",
                            route.tag(), upstreamRegistry.current(route).label(0), serviceName);
                } else {
                    log.info("路由 {} 使用 Nacos 实例 {}（service={}）", route.tag(), uris, serviceName);
                }
            }
        } catch (Exception e) {
            boolean changed = fallback(route);
            if (!errorStates[ordinal] || changed) {
                errorStates[ordinal] = true;
                log.warn("Nacos 服务发现失败，路由 {} 回退静态上游（service={}）: err={}",
                        route.tag(), serviceName, e.toString());
            }
        }
    }

    private boolean fallback(GatewayRouter.Route route) {
        boolean changed = upstreamRegistry.updateDiscovered(route, List.of());
        discoveredCounts.set(route.ordinal(), 0);
        return changed;
    }

    private NamingService ensureClient() throws Exception {
        NamingService current = namingService;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (namingService == null) {
                namingService = NacosFactory.createNamingService(clientProperties());
            }
            return namingService;
        }
    }

    private void closeClient() {
        NamingService current = namingService;
        namingService = null;
        if (current != null) {
            try {
                current.shutDown();
            } catch (Exception ignored) {
                // 重建客户端前关闭旧客户端，忽略异常
            }
        }
    }

    private Properties clientProperties() {
        Properties props = new Properties();
        props.put(PropertyKeyConst.SERVER_ADDR, properties.getServerAddr());
        String namespace = properties.getNamespace();
        if (namespace != null && !namespace.isBlank() && !"public".equalsIgnoreCase(namespace.trim())) {
            props.put(PropertyKeyConst.NAMESPACE, namespace.trim());
        }
        if (properties.getUsername() != null && !properties.getUsername().isBlank()) {
            props.put(PropertyKeyConst.USERNAME, properties.getUsername());
            props.put(PropertyKeyConst.PASSWORD, properties.getPassword() == null ? "" : properties.getPassword());
        }
        return props;
    }

    String serviceName(GatewayRouter.Route route) {
        return switch (route) {
            case ACCOUNT -> properties.getAccountService();
            case TRADE -> properties.getTradeService();
            case PRODUCT -> properties.getProductService();
            case BACKEND -> properties.getBackendService();
            case NOTIFY -> properties.getNotifyService();
            case AGENT -> properties.getAgentService();
        };
    }

    /**
     * 将 Nacos 实例转为网关上游 URI 列表：仅保留 healthy && enabled && weight>0 且 ip/port 合法的实例，
     * 规范为 http://ip:port（IPv6 加方括号），去重并按字典序排序保证顺序稳定。
     */
    static List<String> toUpstreamUris(List<Instance> instances) {
        if (instances == null || instances.isEmpty()) {
            return List.of();
        }
        Set<String> uris = new TreeSet<>();
        for (Instance instance : instances) {
            if (instance == null) {
                continue;
            }
            if (!instance.isHealthy() || !instance.isEnabled() || instance.getWeight() <= 0) {
                continue;
            }
            String ip = instance.getIp();
            int port = instance.getPort();
            if (ip == null || ip.isBlank() || port <= 0) {
                continue;
            }
            String trimmedIp = ip.trim();
            String host = trimmedIp.indexOf(':') >= 0 && !trimmedIp.startsWith("[")
                    ? "[" + trimmedIp + "]" : trimmedIp;
            uris.add("http://" + host + ":" + port);
        }
        return List.copyOf(uris);
    }
}
