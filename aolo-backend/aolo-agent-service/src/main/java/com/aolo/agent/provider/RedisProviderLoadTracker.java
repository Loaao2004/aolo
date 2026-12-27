package com.aolo.agent.provider;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 基于 Redis 的在途计数：键 aolo:agent:inflight:{providerId}，INCR 时刷新 120 秒过期兜底，
 * 多实例部署下仍能反映各厂商整体压力；Redis 异常时降级为 0，不阻断对话。
 */
@Slf4j
@Component
public class RedisProviderLoadTracker implements ProviderLoadTracker {

    private static final String PREFIX = "aolo:agent:inflight:";
    private static final Duration TTL = Duration.ofSeconds(120);

    private final StringRedisTemplate redis;

    public RedisProviderLoadTracker(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public int increment(long providerId) {
        String key = PREFIX + providerId;
        try {
            Long value = redis.opsForValue().increment(key);
            redis.expire(key, TTL);
            return value == null ? 1 : Math.max(1, value.intValue());
        } catch (Exception e) {
            log.warn("在途计数 INCR 失败: providerId={}, err={}", providerId, e.getMessage());
            return 1;
        }
    }

    @Override
    public void decrement(long providerId) {
        String key = PREFIX + providerId;
        try {
            Long value = redis.opsForValue().decrement(key);
            if (value != null && value < 0) {
                redis.delete(key);
            }
        } catch (Exception e) {
            log.warn("在途计数 DECR 失败: providerId={}, err={}", providerId, e.getMessage());
        }
    }

    @Override
    public int current(long providerId) {
        try {
            String value = redis.opsForValue().get(PREFIX + providerId);
            return value == null ? 0 : Math.max(0, Integer.parseInt(value));
        } catch (Exception e) {
            return 0;
        }
    }
}
