package com.aolo.trade.notification.service;

import com.aolo.trade.notification.entity.NotifyOutbox;
import com.aolo.trade.notification.mapper.NotifyOutboxMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * 通知事件 Outbox 投递器（Phase 3.2）：
 * 轮询 notify_outbox（NEW 且到期）→ XADD 到 Redis Stream aolo:notify:requested → 成功标记 SENT；
 * 失败按指数退避重试（最多 10 次后 FAILED，留待人工重放）；多实例用 Redis 锁防止并发扫描；
 * 事务提交后立即异步触发一次（毫秒级延迟），定时任务兜底（500ms）。
 */
@Slf4j
@Component
public class NotifyOutboxRelay {

    public static final String STREAM_KEY = "aolo:notify:requested";

    private static final String LOCK_KEY = "aolo:task:notify-outbox-relay";
    private static final Duration LOCK_TTL = Duration.ofSeconds(15);
    private static final int BATCH_SIZE = 50;
    private static final int MAX_ROUNDS = 5;
    private static final int MAX_ATTEMPTS = 10;
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final NotifyOutboxMapper outboxMapper;
    private final StringRedisTemplate redisTemplate;
    private final Counter publishedCounter;
    private final Counter failedCounter;
    private final ExecutorService immediateExecutor;

    public NotifyOutboxRelay(NotifyOutboxMapper outboxMapper,
                             StringRedisTemplate redisTemplate,
                             MeterRegistry meterRegistry) {
        this.outboxMapper = outboxMapper;
        this.redisTemplate = redisTemplate;
        Gauge.builder("aolo.notify.outbox.pending", outboxMapper, mapper -> {
                    try {
                        return mapper.countPending();
                    } catch (Exception e) {
                        return 0L;
                    }
                })
                .description("交易域通知 Outbox 待投递事件数（status=NEW）")
                .register(meterRegistry);
        this.publishedCounter = Counter.builder("aolo.notify.outbox.published")
                .description("通知 Outbox 事件成功投递到 Redis Stream 的次数")
                .register(meterRegistry);
        this.failedCounter = Counter.builder("aolo.notify.outbox.failed")
                .description("通知 Outbox 事件投递失败次数")
                .register(meterRegistry);
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "notify-outbox-relay");
            thread.setDaemon(true);
            return thread;
        };
        this.immediateExecutor = Executors.newSingleThreadExecutor(factory);
    }

    @Scheduled(fixedDelayString = "${app.notify.outbox.relay-interval-ms:500}")
    public void relayScheduled() {
        try {
            relayPending();
        } catch (Exception e) {
            log.debug("通知 Outbox 定时投递异常: {}", e.getMessage());
        }
    }

    /**
     * 在事务内调用：提交后异步触发一次投递；无事务则立即异步触发。
     */
    public void triggerAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    triggerImmediate();
                }
            });
        } else {
            triggerImmediate();
        }
    }

    private void triggerImmediate() {
        try {
            immediateExecutor.execute(() -> {
                try {
                    relayPending();
                } catch (Exception e) {
                    log.debug("通知 Outbox 即时投递异常，等待定时重试: {}", e.getMessage());
                }
            });
        } catch (Exception e) {
            log.debug("通知 Outbox 即时投递提交失败: {}", e.getMessage());
        }
    }

    /**
     * 扫描并投递待发送的 Outbox 事件。
     *
     * @return 本轮成功投递数量
     */
    public int relayPending() {
        String lockToken = UUID.randomUUID().toString();
        Boolean locked;
        try {
            locked = redisTemplate.opsForValue().setIfAbsent(LOCK_KEY, lockToken, LOCK_TTL);
        } catch (Exception e) {
            log.debug("通知 Outbox 投递锁获取失败: {}", e.getMessage());
            return 0;
        }
        if (!Boolean.TRUE.equals(locked)) {
            return 0;
        }
        try {
            int published = 0;
            for (int round = 0; round < MAX_ROUNDS; round++) {
                LocalDateTime now = LocalDateTime.now();
                List<NotifyOutbox> rows = outboxMapper.selectList(new LambdaQueryWrapper<NotifyOutbox>()
                        .eq(NotifyOutbox::getStatus, "NEW")
                        .and(wrapper -> wrapper.isNull(NotifyOutbox::getNextRetryAt)
                                .or().le(NotifyOutbox::getNextRetryAt, now))
                        .orderByAsc(NotifyOutbox::getId)
                        .last("LIMIT " + BATCH_SIZE));
                if (rows.isEmpty()) {
                    break;
                }
                for (NotifyOutbox row : rows) {
                    try {
                        publish(row);
                        LocalDateTime sentAt = LocalDateTime.now();
                        outboxMapper.update(null, new LambdaUpdateWrapper<NotifyOutbox>()
                                .eq(NotifyOutbox::getId, row.getId())
                                .eq(NotifyOutbox::getStatus, "NEW")
                                .set(NotifyOutbox::getStatus, "SENT")
                                .set(NotifyOutbox::getSentAt, sentAt)
                                .set(NotifyOutbox::getUpdatedAt, sentAt)
                                .set(NotifyOutbox::getLastError, null));
                        published++;
                        publishedCounter.increment();
                    } catch (Exception e) {
                        markFailed(row, e);
                        failedCounter.increment();
                    }
                }
            }
            return published;
        } finally {
            try {
                redisTemplate.execute(UNLOCK_SCRIPT, List.of(LOCK_KEY), lockToken);
            } catch (Exception ignore) {
                // 解锁失败由 TTL 自动过期兜底
            }
        }
    }

    private void publish(NotifyOutbox row) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("eventId", row.getEventId());
        fields.put("eventType", row.getEventType());
        fields.put("payload", row.getPayload());
        fields.put("createdAt", row.getCreatedAt() == null ? "" : row.getCreatedAt().toString());
        StreamOperations<String, String, String> ops = redisTemplate.opsForStream();
        ops.add(StreamRecords.newRecord().in(STREAM_KEY).ofStrings(fields));
    }

    private void markFailed(NotifyOutbox row, Exception error) {
        int attempts = (row.getRetryCount() == null ? 0 : row.getRetryCount()) + 1;
        boolean dead = attempts >= MAX_ATTEMPTS;
        LocalDateTime now = LocalDateTime.now();
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        if (message.length() > 480) {
            message = message.substring(0, 480);
        }
        outboxMapper.update(null, new LambdaUpdateWrapper<NotifyOutbox>()
                .eq(NotifyOutbox::getId, row.getId())
                .eq(NotifyOutbox::getStatus, "NEW")
                .set(NotifyOutbox::getRetryCount, attempts)
                .set(NotifyOutbox::getStatus, dead ? "FAILED" : "NEW")
                .set(NotifyOutbox::getNextRetryAt, dead ? null : now.plusSeconds(backoffSeconds(attempts)))
                .set(NotifyOutbox::getLastError, message)
                .set(NotifyOutbox::getUpdatedAt, now));
        log.warn("通知 Outbox 投递失败: eventId={}, attempts={}, dead={}, err={}",
                row.getEventId(), attempts, dead, message);
    }

    private long backoffSeconds(int attempts) {
        return Math.min(60L, 1L << Math.min(attempts - 1, 6));
    }

    @PreDestroy
    public void shutdown() {
        immediateExecutor.shutdownNow();
    }
}
