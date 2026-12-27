package com.aolo.agent.provider;

import com.aolo.agent.config.AgentProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 基于 Redis Hash 的厂商健康度与熔断状态：键 aolo:agent:provider:health:{providerId}。
 * 多实例共享成功/失败计数与熔断冷却；Redis 异常时降级为不熔断、不做统计，不阻断对话。
 */
@Slf4j
@Component
public class RedisProviderHealthTracker implements ProviderHealthTracker {

    private static final String PREFIX = "aolo:agent:provider:health:";
    private static final Duration TTL = Duration.ofDays(7);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final StringRedisTemplate redis;
    private final AgentProperties properties;

    public RedisProviderHealthTracker(StringRedisTemplate redis, AgentProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public void recordSuccess(long providerId, long latencyMs) {
        String key = PREFIX + providerId;
        try {
            HashOperations<String, Object, Object> hash = redis.opsForHash();
            hash.increment(key, "success", 1);
            hash.increment(key, "latencySum", Math.max(0, latencyMs));
            hash.increment(key, "latencyCount", 1);
            hash.put(key, "consecutive", "0");
            hash.delete(key, "cooldownUntil");
            redis.expire(key, TTL);
        } catch (Exception e) {
            log.warn("记录厂商成功调用失败: providerId={}, err={}", providerId, e.getMessage());
        }
    }

    @Override
    public boolean recordFailure(long providerId, long latencyMs, String reason) {
        String key = PREFIX + providerId;
        try {
            HashOperations<String, Object, Object> hash = redis.opsForHash();
            hash.increment(key, "failure", 1);
            Long consecutive = hash.increment(key, "consecutive", 1);
            long fails = consecutive == null ? 1 : consecutive;
            String error = reason == null ? "" : reason;
            if (error.length() > 200) {
                error = error.substring(0, 200);
            }
            hash.put(key, "lastError", error);
            hash.put(key, "lastErrorAt", LocalDateTime.now().format(FMT));
            boolean tripped = fails >= Math.max(1, properties.getProviderFailureThreshold());
            if (tripped) {
                long cooldownMs = Math.max(1, properties.getProviderCooldownSeconds()) * 1000L;
                hash.put(key, "cooldownUntil", String.valueOf(System.currentTimeMillis() + cooldownMs));
            }
            redis.expire(key, TTL);
            return tripped;
        } catch (Exception e) {
            log.warn("记录厂商失败调用失败: providerId={}, err={}", providerId, e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isOpen(long providerId) {
        try {
            Object value = redis.opsForHash().get(PREFIX + providerId, "cooldownUntil");
            return value != null && parseLong(value, 0) > System.currentTimeMillis();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public ProviderHealth health(long providerId) {
        try {
            Map<Object, Object> entries = redis.opsForHash().entries(PREFIX + providerId);
            if (entries.isEmpty()) {
                return ProviderHealth.empty();
            }
            long success = parseLong(entries.get("success"), 0);
            long failure = parseLong(entries.get("failure"), 0);
            int consecutive = (int) parseLong(entries.get("consecutive"), 0);
            long latencySum = parseLong(entries.get("latencySum"), 0);
            long latencyCount = parseLong(entries.get("latencyCount"), 0);
            long avgLatency = latencyCount > 0 ? Math.round((double) latencySum / latencyCount) : 0;
            long cooldownUntil = parseLong(entries.get("cooldownUntil"), 0);
            long remaining = Math.max(0, cooldownUntil - System.currentTimeMillis());
            String lastError = entries.get("lastError") == null ? null : String.valueOf(entries.get("lastError"));
            String lastErrorAt = entries.get("lastErrorAt") == null ? null : String.valueOf(entries.get("lastErrorAt"));
            return new ProviderHealth(success, failure, consecutive, avgLatency, remaining > 0, remaining, lastError, lastErrorAt);
        } catch (Exception e) {
            return ProviderHealth.empty();
        }
    }

    @Override
    public void reset(long providerId) {
        try {
            redis.delete(PREFIX + providerId);
        } catch (Exception e) {
            log.warn("清除厂商健康度失败: providerId={}, err={}", providerId, e.getMessage());
        }
    }

    private static long parseLong(Object value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
