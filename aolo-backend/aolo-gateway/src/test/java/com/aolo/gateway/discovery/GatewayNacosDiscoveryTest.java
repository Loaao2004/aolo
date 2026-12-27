package com.aolo.gateway.discovery;

import com.aolo.gateway.config.GatewayProperties;
import com.aolo.gateway.proxy.GatewayRouter;
import com.aolo.gateway.proxy.UpstreamRegistry;
import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Phase 4.2：网关 Nacos 发现逻辑单测（不需要运行中的 Nacos）。
 */
class GatewayNacosDiscoveryTest {

    private static Instance instance(String ip, int port) {
        Instance instance = new Instance();
        instance.setIp(ip);
        instance.setPort(port);
        instance.setWeight(1.0d);
        instance.setHealthy(true);
        instance.setEnabled(true);
        return instance;
    }

    private static GatewayNacosDiscovery newDiscovery(UpstreamRegistry registry) {
        return new GatewayNacosDiscovery(new GatewayDiscoveryProperties(), registry, new SimpleMeterRegistry());
    }

    @Test
    void toUpstreamUrisFiltersUnhealthyDisabledZeroWeightAndInvalidInstances() {
        Instance healthyB = instance("10.0.0.2", 8082);
        Instance healthyA = instance("10.0.0.1", 8082);
        Instance duplicate = instance("10.0.0.1", 8082);
        Instance unhealthy = instance("10.0.0.3", 8082);
        unhealthy.setHealthy(false);
        Instance disabled = instance("10.0.0.4", 8082);
        disabled.setEnabled(false);
        Instance zeroWeight = instance("10.0.0.5", 8082);
        zeroWeight.setWeight(0);
        Instance badPort = instance("10.0.0.6", 0);
        Instance blankIp = instance(" ", 8082);
        Instance ipv6 = instance("::1", 8080);

        List<String> uris = GatewayNacosDiscovery.toUpstreamUris(
                List.of(healthyB, healthyA, duplicate, unhealthy, disabled, zeroWeight, badPort, blankIp, ipv6));
        assertEquals(List.of("http://10.0.0.1:8082", "http://10.0.0.2:8082", "http://[::1]:8080"), uris);
        assertTrue(GatewayNacosDiscovery.toUpstreamUris(List.of()).isEmpty());
        assertTrue(GatewayNacosDiscovery.toUpstreamUris(null).isEmpty());
    }

    @Test
    void defaultServiceNamesMatchSpringApplicationNames() {
        GatewayNacosDiscovery discovery = newDiscovery(new UpstreamRegistry(new GatewayProperties()));
        assertEquals("aolo-account-service", discovery.serviceName(GatewayRouter.Route.ACCOUNT));
        assertEquals("aolo-product-service", discovery.serviceName(GatewayRouter.Route.PRODUCT));
        assertEquals("aolo-trade-service", discovery.serviceName(GatewayRouter.Route.TRADE));
        assertEquals("aolo-backend", discovery.serviceName(GatewayRouter.Route.BACKEND));
        assertEquals("aolo-notify-service", discovery.serviceName(GatewayRouter.Route.NOTIFY));
        assertEquals("aolo-agent-service", discovery.serviceName(GatewayRouter.Route.AGENT));
    }

    @Test
    void refreshRouteUsesHealthyNacosInstances() throws Exception {
        UpstreamRegistry registry = new UpstreamRegistry(new GatewayProperties());
        GatewayNacosDiscovery discovery = newDiscovery(registry);
        NamingService naming = mock(NamingService.class);
        when(naming.selectInstances("aolo-account-service", "DEFAULT_GROUP", true, true))
                .thenReturn(List.of(instance("10.0.0.2", 8084), instance("10.0.0.1", 8084)));

        discovery.refreshRoute(naming, GatewayRouter.Route.ACCOUNT);

        assertTrue(registry.usingDiscovered(GatewayRouter.Route.ACCOUNT));
        assertEquals(List.of("http://10.0.0.1:8084", "http://10.0.0.2:8084"),
                registry.current(GatewayRouter.Route.ACCOUNT).upstreams());
        assertFalse(registry.usingDiscovered(GatewayRouter.Route.TRADE));
    }

    @Test
    void refreshRouteFallsBackToStaticWhenNacosEmptyOrError() throws Exception {
        UpstreamRegistry registry = new UpstreamRegistry(new GatewayProperties());
        GatewayNacosDiscovery discovery = newDiscovery(registry);
        NamingService naming = mock(NamingService.class);
        doReturn(List.of(instance("10.0.0.9", 8085)))
                .when(naming).selectInstances("aolo-product-service", "DEFAULT_GROUP", true, true);
        discovery.refreshRoute(naming, GatewayRouter.Route.PRODUCT);
        assertTrue(registry.usingDiscovered(GatewayRouter.Route.PRODUCT));

        doThrow(new NacosException(500, "nacos down"))
                .when(naming).selectInstances("aolo-product-service", "DEFAULT_GROUP", true, true);
        discovery.refreshRoute(naming, GatewayRouter.Route.PRODUCT);
        assertFalse(registry.usingDiscovered(GatewayRouter.Route.PRODUCT));
        assertEquals("http://127.0.0.1:8085", registry.current(GatewayRouter.Route.PRODUCT).uri(0));

        doReturn(List.of())
                .when(naming).selectInstances("aolo-product-service", "DEFAULT_GROUP", true, true);
        discovery.refreshRoute(naming, GatewayRouter.Route.PRODUCT);
        assertFalse(registry.usingDiscovered(GatewayRouter.Route.PRODUCT));
        assertEquals("http://127.0.0.1:8085", registry.current(GatewayRouter.Route.PRODUCT).uri(0));
    }
}
