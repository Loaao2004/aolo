package com.aolo.common.cache;

import com.aolo.common.metrics.BusinessMetrics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 通用 Redis 缓存读写；Redis 异常时降级为直接查库，不影响主流程。
 */
@Slf4j
@Service
public class CacheService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final BusinessMetrics metrics;

    public CacheService(RedisTemplate<String, Object> redisTemplate, BusinessMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.metrics = metrics;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        try {
            T value = (T) redisTemplate.opsForValue().get(key);
            if (value == null) {
                metrics.cacheMiss();
            } else {
                metrics.cacheHit();
            }
            return value;
        } catch (Exception e) {
            metrics.cacheMiss();
            log.warn("读取缓存失败，key={}，降级查库：{}", key, e.getMessage());
            return null;
        }
    }

    public void put(String key, Object value, Duration ttl) {
        if (value == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, value, ttl);
        } catch (Exception e) {
            log.warn("写入缓存失败，key={}：{}", key, e.getMessage());
        }
    }

    public void evict(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("删除缓存失败，key={}：{}", key, e.getMessage());
        }
    }

    /**
     * 按前缀清理缓存，使用 SCAN 避免阻塞 Redis。
     */
    public void evictByPrefix(String prefix) {
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions()
                .match(prefix + "*")
                .count(200)
                .build())) {
            List<String> keys = new ArrayList<>();
            cursor.forEachRemaining(keys::add);
            if (!keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (Exception e) {
            log.warn("按前缀清理缓存失败，prefix={}：{}", prefix, e.getMessage());
        }
    }
}
