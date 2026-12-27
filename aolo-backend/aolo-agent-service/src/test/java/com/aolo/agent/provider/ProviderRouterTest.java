package com.aolo.agent.provider;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 厂商分流规则：最少在途优先、权重优先、排除已尝试厂商、并列时加权随机。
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

    @Test
    void picksLeastLoadedProvider() {
        MemoryTracker tracker = new MemoryTracker();
        Provider busy = provider(1, 1, true);
        Provider idle = provider(2, 1, true);
        tracker.set(1, 2);
        tracker.set(2, 0);
        ProviderRouter router = new ProviderRouter(tracker, new Random(1));
        Optional<Provider> selected = router.select(List.of(busy, idle), Set.of());
        assertTrue(selected.isPresent());
        assertEquals(2L, selected.get().getId());
    }

    @Test
    void higherWeightWinsWhenIdle() {
        MemoryTracker tracker = new MemoryTracker();
        Provider heavy = provider(1, 10, true);
        Provider light = provider(2, 1, true);
        ProviderRouter router = new ProviderRouter(tracker, new Random(1));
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
        ProviderRouter router = new ProviderRouter(tracker, new Random(1));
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
        ProviderRouter router = new ProviderRouter(tracker, new Random(42));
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
        ProviderRouter router = new ProviderRouter(tracker, new Random(1));
        // (3+1)/2 = 2.0 vs (1+1)/1 = 2.0 并列，再增加在途后应选轻载的 light
        tracker.set(1, 4);
        assertEquals(2L, router.select(List.of(heavy, light), Set.of()).orElseThrow().getId());
    }
}
