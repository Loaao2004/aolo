package com.aolo.trade.notification.service;

import com.aolo.trade.notification.event.NotificationCreatedEvent;
import com.aolo.trade.notification.ws.NotificationWebSocketHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 通知实时推送：处于事务中则等提交后推送（保证客户端回查能读到未读）；无事务时立即推送。
 */
@Slf4j
@Component
public class NotificationPushListener {

    private final NotificationWebSocketHandler webSocketHandler;
    private final NotificationService notificationService;

    public NotificationPushListener(NotificationWebSocketHandler webSocketHandler,
                                    NotificationService notificationService) {
        this.webSocketHandler = webSocketHandler;
        this.notificationService = notificationService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        try {
            long unread = notificationService.unreadCount(event.receiverType(), event.receiverId());
            webSocketHandler.push(event.receiverType(), event.receiverId(), unread, event.notification());
        } catch (Exception e) {
            log.warn("通知 WebSocket 推送失败: type={}, id={}, err={}",
                    event.receiverType(), event.receiverId(), e.getMessage());
        }
    }
}
