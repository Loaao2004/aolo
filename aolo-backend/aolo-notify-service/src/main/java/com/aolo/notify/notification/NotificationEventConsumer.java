package com.aolo.notify.notification;

import com.aolo.notify.push.NotificationPushSubscriber;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 通知域事件消费者（Phase 3.2）：
 * 订阅 Redis Stream aolo:notify:requested（consumer group aolo-notify）→ 按 dedupe_key 幂等写入
 * 独立 schema aolo_notify.notification → 落库成功后发布 aolo:notify:push 推送 WS；失败不 ACK，
 * 超过 30s 的 pending 消息由 XCLAIM 回收到当前实例重试（至少一次 + 幂等 = 不丢不重）。
 */
@Slf4j
@Component
public class NotificationEventConsumer {

    public static final String STREAM_KEY = "aolo:notify:requested";
    public static final String GROUP = "aolo-notify";
    public static final String EVENT_TYPE_NOTIFICATION_REQUESTED = "NOTIFICATION_REQUESTED";

    private static final int BATCH_SIZE = 20;
    private static final long CLAIM_IDLE_MS = 30_000L;
    private static final long CLAIM_INTERVAL_MS = 5_000L;
    private static final String CONSUMER_NAME = "notify-" + UUID.randomUUID().toString().substring(0, 8);

    private final StringRedisTemplate redisTemplate;
    private final JdbcTemplate notifyJdbcTemplate;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private volatile boolean groupReady = false;
    private long lastClaimAt = 0L;

    public NotificationEventConsumer(StringRedisTemplate redisTemplate,
                                     @Qualifier("notifyJdbcTemplate") JdbcTemplate notifyJdbcTemplate,
                                     ObjectMapper objectMapper,
                                     MeterRegistry meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.notifyJdbcTemplate = notifyJdbcTemplate;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
    }

    @Scheduled(fixedDelay = 200)
    public void poll() {
        try {
            if (!groupReady) {
                ensureGroup();
                if (!groupReady) {
                    return;
                }
            }
            StreamOperations<String, String, String> ops = redisTemplate.opsForStream();
            List<MapRecord<String, String, String>> records = ops.read(
                    Consumer.from(GROUP, CONSUMER_NAME),
                    StreamReadOptions.empty().count(BATCH_SIZE),
                    StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed()));
            if (records != null && !records.isEmpty()) {
                processRecords(ops, records);
            }
            maybeClaimPending(ops);
        } catch (Exception e) {
            // 消费组不存在（如 Redis 数据被清空/重建）或其他读异常：下一轮重新校验/创建消费组
            groupReady = false;
            log.debug("通知事件消费轮询异常: {}", e.getMessage());
        }
    }

    private void ensureGroup() {
        try {
            redisTemplate.execute((RedisCallback<String>) connection ->
                    connection.streamCommands().xGroupCreate(
                            STREAM_KEY.getBytes(StandardCharsets.UTF_8), GROUP, ReadOffset.from("0"), true));
            groupReady = true;
            log.info("已创建通知事件消费组: stream={}, group={}", STREAM_KEY, GROUP);
        } catch (Exception e) {
            if (containsBusyGroup(e)) {
                groupReady = true;
            } else {
                log.debug("通知事件消费组初始化失败，稍后重试: {}", e.getMessage());
            }
        }
    }

    private static boolean containsBusyGroup(Throwable error) {
        Throwable current = error;
        int depth = 0;
        while (current != null && depth++ < 8) {
            String message = current.getMessage();
            if (message != null && message.contains("BUSYGROUP")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void processRecords(StreamOperations<String, String, String> ops,
                                List<MapRecord<String, String, String>> records) {
        List<RecordId> ackIds = new ArrayList<>();
        for (MapRecord<String, String, String> record : records) {
            if (processRecord(record)) {
                ackIds.add(record.getId());
            }
        }
        if (!ackIds.isEmpty()) {
            ops.acknowledge(STREAM_KEY, GROUP, ackIds.toArray(new RecordId[0]));
        }
    }

    /**
     * 处理单条事件；返回 true 表示应 ACK（已落库/重复/非法消息），false 表示保留 pending 稍后重试。
     */
    private boolean processRecord(MapRecord<String, String, String> record) {
        Map<String, String> fields = record.getValue();
        String eventType = fields.get("eventType");
        if (!EVENT_TYPE_NOTIFICATION_REQUESTED.equals(eventType)) {
            log.debug("忽略非通知请求事件: eventType={}", eventType);
            return true;
        }
        NotificationRequestedPayload payload;
        try {
            payload = objectMapper.readValue(fields.get("payload"), NotificationRequestedPayload.class);
        } catch (Exception e) {
            log.warn("通知事件载荷解析失败，跳过: eventId={}, err={}", fields.get("eventId"), e.getMessage());
            meterRegistry.counter("aolo.notify.stream.consumed", "result", "invalid").increment();
            return true;
        }
        if (payload.receiverType() == null || payload.receiverType().isBlank()
                || payload.receiverId() == null || payload.type() == null || payload.type().isBlank()
                || payload.title() == null || payload.title().isBlank()) {
            log.warn("通知事件缺少必要字段，跳过: eventId={}", fields.get("eventId"));
            meterRegistry.counter("aolo.notify.stream.consumed", "result", "invalid").increment();
            return true;
        }
        try {
            LocalDateTime createTime = parseCreateTime(payload.createTime());
            InsertResult result = insertIfAbsent(payload, createTime);
            if (result == null) {
                meterRegistry.counter("aolo.notify.stream.consumed", "result", "duplicate").increment();
                log.debug("通知事件重复（dedupeKey 已存在），跳过: {}", payload.dedupeKey());
                return true;
            }
            meterRegistry.counter("aolo.notify.stream.consumed", "result", "inserted").increment();
            publishPush(payload, result);
            return true;
        } catch (Exception e) {
            log.warn("通知事件落库失败，保留 pending 等待重试: eventId={}, err={}",
                    fields.get("eventId"), e.getMessage());
            meterRegistry.counter("aolo.notify.stream.consumed", "result", "error").increment();
            return false;
        }
    }

    /**
     * 幂等写入：dedupe_key 唯一键冲突时 INSERT IGNORE 影响 0 行，返回 null（视为重复消息）。
     */
    private InsertResult insertIfAbsent(NotificationRequestedPayload payload, LocalDateTime createTime) {
        String sql = "INSERT IGNORE INTO notification "
                + "(receiver_type, receiver_id, type, title, content, biz_type, biz_no, read_flag, dedupe_key, create_time) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int updated = notifyJdbcTemplate.update(connection -> {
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
        if (updated == 0) {
            return null;
        }
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("通知插入未返回主键");
        }
        return new InsertResult(key.longValue(), createTime);
    }

    private void publishPush(NotificationRequestedPayload payload, InsertResult result) {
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
            meterRegistry.counter("aolo.notify.stream.push", "result", "ok").increment();
        } catch (Exception e) {
            // 通知已落库，推送失败前端仍可经 REST/轮询兜底；消息照常 ACK
            log.warn("通知推送事件发布失败: type={}, id={}, err={}",
                    payload.receiverType(), payload.receiverId(), e.getMessage());
            meterRegistry.counter("aolo.notify.stream.push", "result", "failed").increment();
        }
    }

    private void maybeClaimPending(StreamOperations<String, String, String> ops) {
        long now = System.currentTimeMillis();
        if (now - lastClaimAt < CLAIM_INTERVAL_MS) {
            return;
        }
        lastClaimAt = now;
        try {
            PendingMessages pending = ops.pending(STREAM_KEY, GROUP, Range.unbounded(), 50);
            if (pending == null || pending.isEmpty()) {
                return;
            }
            List<RecordId> staleIds = new ArrayList<>();
            for (PendingMessage message : pending) {
                if (message.getElapsedTimeSinceLastDelivery().toMillis() >= CLAIM_IDLE_MS) {
                    staleIds.add(message.getId());
                }
            }
            if (staleIds.isEmpty()) {
                return;
            }
            List<MapRecord<String, String, String>> claimed = ops.claim(
                    STREAM_KEY, GROUP, CONSUMER_NAME, Duration.ofMillis(CLAIM_IDLE_MS),
                    staleIds.toArray(new RecordId[0]));
            if (claimed != null && !claimed.isEmpty()) {
                meterRegistry.counter("aolo.notify.stream.claimed").increment(claimed.size());
                log.info("回收通知事件 pending 消息 {} 条", claimed.size());
                processRecords(ops, claimed);
            }
        } catch (Exception e) {
            log.debug("通知事件 pending 回收检查失败: {}", e.getMessage());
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
