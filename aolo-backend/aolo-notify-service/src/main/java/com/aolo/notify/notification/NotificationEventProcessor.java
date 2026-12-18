package com.aolo.notify.notification;

import com.aolo.notify.push.NotificationPushSubscriber;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 通知事件共享处理器（Phase 4.3 从 NotificationEventConsumer 抽出）：
 * 解析/校验 NOTIFICATION_REQUESTED 载荷 → 按 dedupe_key 幂等 INSERT IGNORE 写入 aolo_notify.notification →
 * 仅新插入时查未读数并 PUBLISH aolo:notify:push 推送 WS（推送链路不变）。
 * Redis Stream 消费者（aolo.notify.stream）与 RabbitMQ 消费者（aolo.notify.mq）共用，
 * 指标前缀由调用方传入，旧 Stream 指标名与语义保持不变。
 */
@Slf4j
@Component
public class NotificationEventProcessor {

    public static final String EVENT_TYPE_NOTIFICATION_REQUESTED = "NOTIFICATION_REQUESTED";

    public enum Outcome { INSERTED, DUPLICATE, INVALID, IGNORED, ERROR }

    public record Result(Outcome outcome, String errorMessage) {
    }

    private final StringRedisTemplate redisTemplate;
    private final JdbcTemplate notifyJdbcTemplate;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    public NotificationEventProcessor(StringRedisTemplate redisTemplate,
                                      @Qualifier("notifyJdbcTemplate") JdbcTemplate notifyJdbcTemplate,
                                      ObjectMapper objectMapper,
                                      MeterRegistry meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.notifyJdbcTemplate = notifyJdbcTemplate;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
    }

    /**
     * 处理一条通知事件。
     *
     * @param eventId      Outbox 事件 ID（日志/追踪用，可空）
     * @param eventType    事件类型（仅 NOTIFICATION_REQUESTED 处理，其余忽略并 ACK）
     * @param payloadJson  NotificationRequestedPayload JSON 字符串
     * @param metricPrefix 指标前缀：aolo.notify.stream（Redis Stream）/ aolo.notify.mq（RabbitMQ）
     * @return 处理结果；ERROR 时由消费者决定保留 pending 或进入重试/死信流程
     */
    public Result process(String eventId, String eventType, String payloadJson, String metricPrefix) {
        if (!EVENT_TYPE_NOTIFICATION_REQUESTED.equals(eventType)) {
            log.debug("忽略非通知请求事件: eventId={}, eventType={}", eventId, eventType);
            return new Result(Outcome.IGNORED, null);
        }
        NotificationRequestedPayload payload;
        try {
            payload = objectMapper.readValue(payloadJson, NotificationRequestedPayload.class);
        } catch (Exception e) {
            log.warn("通知事件载荷解析失败，跳过: eventId={}, err={}", eventId, e.getMessage());
            meterRegistry.counter(metricPrefix + ".consumed", "result", "invalid").increment();
            return new Result(Outcome.INVALID, "invalid payload");
        }
        if (payload == null || payload.receiverType() == null || payload.receiverType().isBlank()
                || payload.receiverId() == null || payload.type() == null || payload.type().isBlank()
                || payload.title() == null || payload.title().isBlank()) {
            log.warn("通知事件缺少必要字段，跳过: eventId={}", eventId);
            meterRegistry.counter(metricPrefix + ".consumed", "result", "invalid").increment();
            return new Result(Outcome.INVALID, "missing fields");
        }
        try {
            LocalDateTime createTime = parseCreateTime(payload.createTime());
            InsertResult result = insertIfAbsent(payload, createTime);
            if (result == null) {
                meterRegistry.counter(metricPrefix + ".consumed", "result", "duplicate").increment();
                log.debug("通知事件重复（dedupeKey 已存在），跳过: {}", payload.dedupeKey());
                return new Result(Outcome.DUPLICATE, null);
            }
            meterRegistry.counter(metricPrefix + ".consumed", "result", "inserted").increment();
            publishPush(payload, result, metricPrefix);
            return new Result(Outcome.INSERTED, null);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.warn("通知事件落库失败: eventId={}, err={}", eventId, message);
            meterRegistry.counter(metricPrefix + ".consumed", "result", "error").increment();
            return new Result(Outcome.ERROR, message);
        }
    }

    /**
     * 幂等写入：普通 INSERT + 捕获唯一键冲突（DuplicateKeyException）视为重复消息返回 null。
     * 使用普通 INSERT 而非 INSERT IGNORE：避免 IGNORE 把数据超长等真实错误降级为 warning 静默截断，
     * 从而让落库类错误可被消费者识别为 ERROR 进入重试/死信流程；并发重复由 uk_dedupe 唯一键兜底。
     */
    private InsertResult insertIfAbsent(NotificationRequestedPayload payload, LocalDateTime createTime) {
        String sql = "INSERT INTO notification "
                + "(receiver_type, receiver_id, type, title, content, biz_type, biz_no, read_flag, dedupe_key, create_time) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int updated;
        try {
            updated = notifyJdbcTemplate.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, payload.receiverType());
                ps.setLong(2, payload.receiverId());
                ps.setString(3, payload.type());
                ps.setString(4, payload.title());
                ps.setString(5, payload.content());
                ps.setString(6, payload.bizType());
                ps.setString(7, payload.bizNo());
                if (payload.dedupeKey() == null || payload.dedupeKey().isBlank()) {
                    ps.setNull(8, Types.VARCHAR);
                } else {
                    ps.setString(8, payload.dedupeKey());
                }
                ps.setTimestamp(9, Timestamp.valueOf(createTime));
                return ps;
            }, keyHolder);
        } catch (DuplicateKeyException e) {
            return null;
        }
        if (updated == 0) {
            return null;
        }
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("通知插入未返回主键");
        }
        return new InsertResult(key.longValue(), createTime);
    }

    private void publishPush(NotificationRequestedPayload payload, InsertResult result, String metricPrefix) {
        try {
            Long unread = notifyJdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM notification WHERE receiver_type = ? AND receiver_id = ? AND read_flag = 0",
                    Long.class, payload.receiverType(), payload.receiverId());
            NotificationView view = new NotificationView(
                    result.id(), payload.receiverType(), payload.receiverId(),
                    payload.type(), payload.title(), payload.content(), payload.bizType(), payload.bizNo(),
                    Boolean.FALSE, payload.dedupeKey(), result.createTime());
            Map<String, Object> push = new LinkedHashMap<>();
            push.put("receiverType", payload.receiverType());
            push.put("receiverId", payload.receiverId());
            push.put("unreadCount", unread == null ? 0L : unread);
            push.put("notification", view);
            redisTemplate.convertAndSend(NotificationPushSubscriber.CHANNEL,
                    objectMapper.writeValueAsString(push));
            meterRegistry.counter(metricPrefix + ".push", "result", "ok").increment();
        } catch (Exception e) {
            // 通知已落库，推送失败前端仍可经 REST/轮询兜底；消息照常 ACK
            log.warn("通知推送事件发布失败: type={}, id={}, err={}",
                    payload.receiverType(), payload.receiverId(), e.getMessage());
            meterRegistry.counter(metricPrefix + ".push", "result", "failed").increment();
        }
    }

    private LocalDateTime parseCreateTime(String value) {
        if (value == null || value.isBlank()) {
            return LocalDateTime.now().withNano(0);
        }
        try {
            return LocalDateTime.parse(value).withNano(0);
        } catch (Exception e) {
            return LocalDateTime.now().withNano(0);
        }
    }

    private record InsertResult(long id, LocalDateTime createTime) {
    }
}
