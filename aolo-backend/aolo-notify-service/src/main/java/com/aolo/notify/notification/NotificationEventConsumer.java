package com.aolo.notify.notification;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 通知域事件消费者（Phase 3.2 Redis Stream 路径；Phase 4.3 起仅在 app.notify.transport=redis-stream 时生效）：
 * 订阅 Redis Stream aolo:notify:requested（consumer group aolo-notify）→ 共享处理器按 dedupe_key 幂等写入
 * 独立 schema aolo_notify.notification → 落库成功后发布 aolo:notify:push 推送 WS；失败不 ACK，
 * 超过 30s 的 pending 消息由 XCLAIM 回收到当前实例重试（至少一次 + 幂等 = 不丢不重）。
 * RabbitMQ 主路径见 RabbitNotificationEventConsumer。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.notify.transport", havingValue = "redis-stream", matchIfMissing = true)
public class NotificationEventConsumer {

    public static final String STREAM_KEY = "aolo:notify:requested";
    public static final String GROUP = "aolo-notify";
    public static final String EVENT_TYPE_NOTIFICATION_REQUESTED = NotificationEventProcessor.EVENT_TYPE_NOTIFICATION_REQUESTED;
    private static final String METRIC_PREFIX = "aolo.notify.stream";

    private static final int BATCH_SIZE = 20;
    private static final long CLAIM_IDLE_MS = 30_000L;
    private static final long CLAIM_INTERVAL_MS = 5_000L;
    private static final String CONSUMER_NAME = "notify-" + UUID.randomUUID().toString().substring(0, 8);

    private final StringRedisTemplate redisTemplate;
    private final NotificationEventProcessor processor;
    private final MeterRegistry meterRegistry;
    private volatile boolean groupReady = false;
    private long lastClaimAt = 0L;

    public NotificationEventConsumer(StringRedisTemplate redisTemplate,
                                     NotificationEventProcessor processor,
                                     MeterRegistry meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.processor = processor;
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
     * 处理单条事件；返回 true 表示应 ACK（已落库/重复/非法/忽略消息），false 表示保留 pending 稍后重试。
     */
    private boolean processRecord(MapRecord<String, String, String> record) {
        Map<String, String> fields = record.getValue();
        NotificationEventProcessor.Result result = processor.process(
                fields.get("eventId"), fields.get("eventType"), fields.get("payload"), METRIC_PREFIX);
        return result.outcome() != NotificationEventProcessor.Outcome.ERROR;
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
}
