package com.aolo.admin.ops;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

/**
 * 超管「运维监管」内嵌 Grafana 的短期票据：签发后写入 Redis（TTL），浏览器仅持有 HttpOnly Cookie。
 * 仅 {@link OpsController#embedTicket} 在通过平台登录 + SUPER_ADMIN 校验后签发；代理路径只校验票据。
 * 票据 Cookie 的 Path 为 /api/ops，退出登录接口无法读到它，因此按用户维护票据索引，退出时整批吊销。
 */
@Slf4j
@Service
public class OpsTicketService {

    static final String KEY_PREFIX = "aolo:ops:ticket:";
    static final String USER_TICKETS_PREFIX = "aolo:ops:user-tickets:";

    private final StringRedisTemplate redisTemplate;
    private final OpsProperties properties;

    public OpsTicketService(StringRedisTemplate redisTemplate, OpsProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    /** 为超管签发短期票据，返回随机票据 ID。 */
    public String issue(Long userId) {
        String ticket = UUID.randomUUID().toString().replace("-", "");
        Duration ttl = properties.getTicketTtl();
        redisTemplate.opsForValue().set(KEY_PREFIX + ticket, String.valueOf(userId), ttl);
        String userKey = USER_TICKETS_PREFIX + userId;
        redisTemplate.opsForSet().add(userKey, ticket);
        redisTemplate.expire(userKey, ttl);
        return ticket;
    }

    /** 校验票据，返回票据归属的平台用户 ID；无效/过期/Redis 异常返回 null。 */
    public Long resolve(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return null;
        }
        try {
            String value = redisTemplate.opsForValue().get(KEY_PREFIX + ticket);
            return value == null ? null : Long.valueOf(value);
        } catch (Exception e) {
            log.warn("运维监管票据校验失败: {}", e.toString());
            return null;
        }
    }

    /** 吊销该平台用户签发的全部运维票据（退出登录时调用）。 */
    public void revokeAllForUser(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            String userKey = USER_TICKETS_PREFIX + userId;
            Set<String> tickets = redisTemplate.opsForSet().members(userKey);
            if (tickets != null && !tickets.isEmpty()) {
                redisTemplate.delete(tickets.stream().map(t -> KEY_PREFIX + t).toList());
            }
            redisTemplate.delete(userKey);
        } catch (Exception e) {
            log.warn("运维监管票据吊销失败: {}", e.toString());
        }
    }

    public Duration ttl() {
        return properties.getTicketTtl();
    }
}
