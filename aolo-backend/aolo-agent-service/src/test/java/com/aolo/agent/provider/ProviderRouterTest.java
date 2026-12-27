package com.aolo.agent.provider;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 厂商分流规则：最少在途优先、权重优先、排除已尝试厂商、并列时加权随机、熔断冷却期跳过与全部熔断时兜底。
 */
class ProviderRouterTest {

    private static Provider provider(long id, int weight, boolean enabled) {
        Provider p = new Provider();
        p.setId(id);
        p.setName("p" + id);
        p.setWeight(weight);
        p.setEnabled(enabled);
        return p;
    }

    private static class MemoryTracker implements ProviderLoadTracker {
        private final Map<Long, AtomicInteger> counters = new HashMap<>();

        @Override
        public int increment(long providerId) {
            return counters.computeIfAbsent(providerId, k -> new AtomicInteger()).incrementAndGet();
        }

        @Override
        public void decrement(long providerId) {
            counters.computeIfAbsent(providerId, k -> new AtomicInteger()).decrementAndGet();
        }

        @Override
        public int current(long providerId) {
            AtomicInteger c = counters.get(providerId);
            return c == null ? 0 : c.get();
        }

        void set(long id, int value) {
            counters.computeIfAbsent(id, k -> new AtomicInteger()).set(value);
        }
    }

    /** 测试用健康度：只维护哪些厂商处于熔断冷却期。 */
    private static class MemoryHealth implements ProviderHealthTracker {
        private final Set<Long> open = new HashSet<>();

        void open(long providerId) {
            open.add(providerId);
        }

        @Override
        public void recordSuccess(long providerId, long latencyMs) {
            open.remove(providerId);
        }

        @Override
        public boolean recordFailure(long providerId, long latencyMs, String reason) {
            return open.add(providerId);
        }

        @Override
        public boolean isOpen(long providerId) {
            return open.contains(providerId);
        }

        @Override
        public ProviderHealth health(long providerId) {
            return ProviderHealth.empty();
        }

        @Override
        public void reset(long providerId) {
            open.remove(providerId);
        }
    }

    private static ProviderRouter router(MemoryTracker tracker, MemoryHealth health) {
        return new ProviderRouter(tracker, health, new Random(1));
    }

    @Test
    void picksLeastLoadedProvider() {
        MemoryTracker tracker = new MemoryTracker();
        Provider busy = provider(1, 1, true);
        Provider idle = provider(2, 1, true);
        tracker.set(1, 2);
        tracker.set(2, 0);
        Optional<Provider> selected = router(tracker, new MemoryHealth()).select(List.of(busy, idle), Set.of());
        assertTrue(selected.isPresent());
        assertEquals(2L, selected.get().getId());
    }

    @Test
    void higherWeightWinsWhenIdle() {
        MemoryTracker tracker = new MemoryTracker();
        Provider heavy = provider(1, 10, true);
        Provider light = provider(2, 1, true);
        ProviderRouter router = router(tracker, new MemoryHealth());
        for (int i = 0; i < 20; i++) {
            Optional<Provider> selected = router.select(List.of(light, heavy), Set.of());
            assertEquals(1L, selected.orElseThrow().getId());
        }
    }

    @Test
    void excludesTriedProvidersAndDisabledProviders() {
        MemoryTracker tracker = new MemoryTracker();
        Provider p1 = provider(1, 10, true);
        Provider p2 = provider(2, 1, true);
        Provider disabled = provider(3, 10, false);
        ProviderRouter router = router(tracker, new MemoryHealth());
        Optional<Provider> selected = router.select(List.of(p1, p2, disabled), Set.of(1L));
        assertEquals(2L, selected.orElseThrow().getId());
        assertTrue(router.select(List.of(p1, p2), Set.of(1L, 2L)).isEmpty());
        assertTrue(router.select(List.of(disabled), Set.of()).isEmpty());
    }

    @Test
    void equalScoreTieIsDistributedByWeight() {
        MemoryTracker tracker = new MemoryTracker();
        Provider a = provider(1, 1, true);
        Provider b = provider(2, 2, true);
        // a: (0+1)/1 = 1.0；b: (1+1)/2 = 1.0，二者并列，按权重 1:2 随机
        tracker.set(2, 1);
        ProviderRouter router = new ProviderRouter(tracker, new MemoryHealth(), new Random(42));
        int aCount = 0;
        int bCount = 0;
        for (int i = 0; i < 4000; i++) {
            Provider selected = router.select(List.of(a, b), Set.of()).orElseThrow();
            if (selected.getId() == 1L) {
                aCount++;
            } else {
                bCount++;
            }
        }
        assertTrue(aCount > 1050 && aCount < 1600, "weight 1 should be picked about 1/3, got " + aCount);
        assertTrue(bCount > 2400 && bCount < 2950, "weight 2 should be picked about 2/3, got " + bCount);
    }

    @Test
    void loadShiftsTrafficToIdleProvider() {
        MemoryTracker tracker = new MemoryTracker();
        Provider heavy = provider(1, 2, true);
        Provider light = provider(2, 1, true);
        tracker.set(1, 3);
        ProviderRouter router = router(tracker, new MemoryHealth());
        // (3+1)/2 = 2.0 vs (1+1)/1 = 2.0 并列，再增加在途后应选轻载的 light
        tracker.set(1, 4);
        assertEquals(2L, router.select(List.of(heavy, light), Set.of()).orElseThrow().getId());
    }

    @Test
    void skipsProviderInCircuitBreakerCooldown() {
        MemoryTracker tracker = new MemoryTracker();
        MemoryHealth health = new MemoryHealth();
        Provider highWeight = provider(1, 10, true);
        Provider backup = provider(2, 1, true);
        health.open(1L);
        ProviderRouter router = router(tracker, health);
        // 高权重厂商处于熔断冷却期：即使权重更高也应跳过，选择备用厂商
        for (int i = 0; i < 10; i++) {
            Optional<Provider> selected = router.select(List.of(highWeight, backup), Set.of());
            assertEquals(2L, selected.orElseThrow().getId());
        }
        // 冷却期结束后重新参与分流
        health.recordSuccess(1L, 100);
        assertEquals(1L, router.select(List.of(highWeight, backup), Set.of()).orElseThrow().getId());
    }

    @Test
    void fallsBackToAllProvidersWhenEveryBreakerIsOpen() {
        MemoryTracker tracker = new MemoryTracker();
        MemoryHealth health = new MemoryHealth();
        Provider heavy = provider(1, 10, true);
        Provider light = provider(2, 1, true);
        health.open(1L);
        health.open(2L);
        ProviderRouter router = router(tracker, health);
        // 全部厂商都在熔断冷却期时兜底放行，避免无厂商可用
        Optional<Provider> selected = router.select(List.of(light, heavy), Set.of());
        assertTrue(selected.isPresent());
        assertEquals(1L, selected.get().getId());
    }
}
