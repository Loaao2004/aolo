package com.aolo.agent.provider;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * 厂商负载分流：在启用且未尝试过的厂商中，取 (在途请求数 + 1) / 权重 最小者；
 * 若并列最小则按权重加权随机。权重越大越优先获得请求，在途越多则自动让流给空闲厂商。
 */
@Component
public class ProviderRouter {

    private final ProviderLoadTracker loadTracker;
    private final Random random;

    @Autowired
    public ProviderRouter(ProviderLoadTracker loadTracker) {
        this(loadTracker, new Random());
    }

    ProviderRouter(ProviderLoadTracker loadTracker, Random random) {
        this.loadTracker = loadTracker;
        this.random = random;
    }

    public Optional<Provider> select(List<Provider> providers, Set<Long> excluded) {
        List<Provider> candidates = new ArrayList<>();
        for (Provider p : providers) {
            if (p == null || p.getId() == null || !p.isEnabled() || p.getWeight() <= 0) {
                continue;
            }
            if (excluded != null && excluded.contains(p.getId())) {
                continue;
            }
            candidates.add(p);
        }
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        double minScore = Double.MAX_VALUE;
        List<Double> scores = new ArrayList<>(candidates.size());
        for (Provider p : candidates) {
            double score = (loadTracker.current(p.getId()) + 1.0) / p.getWeight();
            scores.add(score);
            if (score < minScore) {
                minScore = score;
            }
        }
        List<Provider> tied = new ArrayList<>();
        int totalWeight = 0;
        for (int i = 0; i < candidates.size(); i++) {
            if (scores.get(i) <= minScore + 1e-9) {
                tied.add(candidates.get(i));
                totalWeight += candidates.get(i).getWeight();
            }
        }
        if (tied.size() == 1) {
            return Optional.of(tied.get(0));
        }
        int hit = random.nextInt(Math.max(1, totalWeight));
        int acc = 0;
        for (Provider p : tied) {
            acc += p.getWeight();
            if (hit < acc) {
                return Optional.of(p);
            }
        }
        return Optional.of(tied.get(tied.size() - 1));
    }
}
