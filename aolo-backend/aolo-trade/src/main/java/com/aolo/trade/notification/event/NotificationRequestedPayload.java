package com.aolo.trade.notification.event;

/**
 * 通知请求事件载荷（Outbox payload）：notify 消费后幂等写入 aolo_notify.notification。
 */
public record NotificationRequestedPayload(
        String receiverType,
        Long receiverId,
        String type,
        String title,
        String content,
        String bizType,
        String bizNo,
        String dedupeKey,
        String createTime) {
}
