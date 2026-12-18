package com.aolo.trade.notification.service;

import com.aolo.trade.notification.entity.NotifyOutbox;
import com.aolo.trade.notification.event.NotificationRequestedPayload;
import com.aolo.trade.notification.mapper.NotifyOutboxMapper;
import com.aolo.trade.port.PlatformUserQueryPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 站内通知生产端（Phase 3.2 / Phase 4.3）：
 * trade 不再直接写 notification 表，而是与业务同事务写 notify_outbox（NotificationRequested），
 * 由 NotifyOutboxRelay 投递到消息队列（RabbitMQ 默认 / Redis Stream 回退），
 * notify 消费后幂等写入独立 schema aolo_notify.notification 并推送 WS。
 * dedupe_key 仍由 Outbox 唯一键与消费端唯一键双重保证幂等。
 */
@Slf4j
@Service
public class NotificationService {

    public static final String RECEIVER_MEMBER = "MEMBER";
    public static final String RECEIVER_MERCHANT = "MERCHANT";
    public static final String RECEIVER_PLATFORM = "PLATFORM";
    public static final String EVENT_TYPE_NOTIFICATION_REQUESTED = "NOTIFICATION_REQUESTED";

    private final NotifyOutboxMapper outboxMapper;
    private final PlatformUserQueryPort platformUserQueryPort;
    private final ObjectMapper objectMapper;
    private final NotifyOutboxRelay outboxRelay;

    public NotificationService(NotifyOutboxMapper outboxMapper,
                               PlatformUserQueryPort platformUserQueryPort,
                               ObjectMapper objectMapper,
                               NotifyOutboxRelay outboxRelay) {
        this.outboxMapper = outboxMapper;
        this.platformUserQueryPort = platformUserQueryPort;
        this.objectMapper = objectMapper;
        this.outboxRelay = outboxRelay;
    }

    public void notifyMember(Long memberId, String type, String title, String content,
                             String bizType, String bizNo, String dedupeSuffix) {
        create(RECEIVER_MEMBER, memberId, type, title, content, bizType, bizNo, dedupeSuffix);
    }

    public void notifyMerchant(Long merchantId, String type, String title, String content,
                               String bizType, String bizNo, String dedupeSuffix) {
        create(RECEIVER_MERCHANT, merchantId, type, title, content, bizType, bizNo, dedupeSuffix);
    }

    public void notifyPlatform(String type, String title, String content,
                               String bizType, String bizNo, String dedupeSuffix) {
        List<Long> userIds = platformUserQueryPort.activePlatformUserIds();
        for (Long userId : userIds) {
            create(RECEIVER_PLATFORM, userId, type, title, content, bizType, bizNo, dedupeSuffix);
        }
    }

    private void create(String receiverType, Long receiverId, String type, String title, String content,
                        String bizType, String bizNo, String dedupeSuffix) {
        if (receiverId == null) {
            return;
        }
        String dedupeKey = null;
        if (dedupeSuffix != null && !dedupeSuffix.isBlank()) {
            String key = receiverType + ":" + receiverId + ":" + dedupeSuffix;
            dedupeKey = key.length() > 120 ? key.substring(0, 120) : key;
        }
        LocalDateTime now = LocalDateTime.now().withNano(0);
        NotificationRequestedPayload payload = new NotificationRequestedPayload(
                receiverType, receiverId, type, title, content, bizType, bizNo, dedupeKey, now.toString());
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.warn("通知事件序列化失败: type={}, id={}, err={}", receiverType, receiverId, e.getMessage());
            return;
        }
        NotifyOutbox outbox = new NotifyOutbox();
        outbox.setEventId(UUID.randomUUID().toString().replace("-", ""));
        outbox.setEventType(EVENT_TYPE_NOTIFICATION_REQUESTED);
        outbox.setDedupeKey(dedupeKey);
        outbox.setPayload(payloadJson);
        outbox.setStatus("NEW");
        outbox.setRetryCount(0);
        outbox.setCreatedAt(now);
        outbox.setUpdatedAt(now);
        try {
            outboxMapper.insert(outbox);
            outboxRelay.triggerAfterCommit();
        } catch (DuplicateKeyException e) {
            log.debug("通知去重跳过: {}", dedupeKey);
        }
    }
}
