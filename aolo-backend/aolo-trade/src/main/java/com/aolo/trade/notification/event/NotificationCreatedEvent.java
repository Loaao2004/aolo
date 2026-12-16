package com.aolo.trade.notification.event;

import com.aolo.trade.notification.entity.Notification;

/**
 * 通知落库成功事件（用于实时推送）。
 */
public record NotificationCreatedEvent(String receiverType, Long receiverId, Notification notification) {
}
