package com.aolo.trade.notification.service;

import com.aolo.trade.notification.entity.Notification;
import com.aolo.trade.notification.event.NotificationCreatedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.HashMap;
import java.util.Map;

/**
 * 通知实时推送（方案 B：推送通道独立为 aolo-notify-service）。
 * 落库事务提交后（无事务立即）把推送载荷发布到 Redis Pub/Sub 频道 aolo:notify:push，
 * 由独立部署的通知服务订阅后经 WebSocket 下发；单体不再持有长连接，保持无状态。
 */
@Slf4j
@Component
public class NotificationPushPublisher {

    public static final String CHANNEL = "aolo:notify:push";

    private final StringRedisTemplate stringRedisTemplate;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    public NotificationPushPublisher(StringRedisTemplate stringRedisTemplate,
                                     NotificationService notificationService,
                                     ObjectMapper objectMapper) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        try {
            long unread = notificationService.unreadCount(event.receiverType(), event.receiverId());
            Notification notification = event.notification();
            Map<String, Object> payload = new HashMap<>();
            payload.put("receiverType", event.receiverType());
            payload.put("receiverId", event.receiverId());
            payload.put("unreadCount", unread);
            payload.put("notification", notification);
            stringRedisTemplate.convertAndSend(CHANNEL, objectMapper.writeValueAsString(payload));
        } catch (Exception e) {
            log.warn("通知推送事件发布失败: type={}, id={}, err={}",
                    event.receiverType(), event.receiverId(), e.getMessage());
        }
    }
}
