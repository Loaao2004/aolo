package com.aolo.notify.notification;

/**
 * 通知请求事件载荷（由交易域 Outbox 经 RabbitMQ 投递；AOLO_NOTIFY_TRANSPORT=redis-stream 时经 Redis Stream 投递）。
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
