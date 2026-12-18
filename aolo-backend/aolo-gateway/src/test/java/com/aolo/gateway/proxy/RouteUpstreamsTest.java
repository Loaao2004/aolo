package com.aolo.gateway.proxy;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 4.2：单路由上游池（静态回退 + Nacos 发现池）单测。
 */
class RouteUpstreamsTest {

    @Test
    void staticPoolUsedWhenDiscoveryAbsent() {
        RouteUpstreams route = new RouteUpstreams(List.of("http://backend:8082"), "http://127.0.0.1:8082");
        assertFalse(route.usingDiscovered());
        assertEquals(1, route.current().size());
        assertEquals("http://backend:8082", route.current().uri(0));
        assertEquals("backend:8082", route.current().label(0));
    }

    @Test
    void staticConfiguredListSupportsCommaSeparatedAndFallback() {
        RouteUpstreams multi = new RouteUpstreams(List.of("http://a:1, http://b:2/"), "http://fallback:1");
        assertEquals(List.of("http://a:1", "http://b:2"), multi.current().upstreams());
        assertEquals("a:1", multi.current().label(0));
        assertEquals("b:2", multi.current().label(1));

        RouteUpstreams empty = new RouteUpstreams(List.of("  "), "http://fallback:1");
        assertEquals(List.of("http://fallback:1"), empty.current().upstreams());
    }

    @Test
    void discoveredInstancesOverrideStaticAndEmptyListFallsBack() {
        RouteUpstreams route = new RouteUpstreams(List.of("http://account:8084"), "http://127.0.0.1:8084");
        assertTrue(route.updateDiscovered(List.of("http://10.0.0.2:8084", "http://10.0.0.1:8084")));
        assertTrue(route.usingDiscovered());
        assertEquals(2, route.current().size());
        assertEquals("10.0.0.2:8084", route.current().label(0));
        assertEquals("10.0.0.1:8084", route.current().label(1));

        assertTrue(route.updateDiscovered(List.of()));
        assertFalse(route.usingDiscovered());
        assertEquals("http://account:8084", route.current().uri(0));
        assertFalse(route.updateDiscovered(List.of()));
    }

    @Test
    void unchangedDiscoveredListKeepsPoolAndRoundRobinCursor() {
        RouteUpstreams route = new RouteUpstreams(List.of("http://account:8084"), "http://127.0.0.1:8084");
        List<String> instances = List.of("http://10.0.0.1:8084", "http://10.0.0.2:8084");
        assertTrue(route.updateDiscovered(instances));
        UpstreamPool pool = route.current();
        assertEquals(0, pool.nextIndex());
        assertEquals(1, pool.nextIndex());

        assertFalse(route.updateDiscovered(List.of("http://10.0.0.1:8084", "http://10.0.0.2:8084")));
        assertSame(pool, route.current());
        assertEquals(0, route.current().nextIndex());
    }

    @Test
    void changedDiscoveredListReplacesPool() {
        RouteUpstreams route = new RouteUpstreams(List.of("http://account:8084"), "http://127.0.0.1:8084");
        assertTrue(route.updateDiscovered(List.of("http://10.0.0.1:8084")));
        UpstreamPool first = route.current();
        assertTrue(route.updateDiscovered(List.of("http://10.0.0.1:8084", "http://10.0.0.2:8084")));
        assertNotSame(first, route.current());
        assertEquals(2, route.current().size());
    }
}
