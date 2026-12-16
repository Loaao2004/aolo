package com.aolo.notify.notification;

import java.time.LocalDateTime;

/**
 * 通知列表项 / 推送载荷中的 notification 对象：
 * 字段与单体 Notification 实体 JSON 完全一致（id/receiverType/receiverId/type/title/content/bizType/bizNo/readFlag/dedupeKey/createTime），
 * 前端三端与 docs/t1216-ux-design.md §2.2 共用同一契约。
 */
public record NotificationView(
        Long id,
        String receiverType,
        Long receiverId,
        String type,
        String title,
        String content,
        String bizType,
        String bizNo,
        Boolean readFlag,
        String dedupeKey,
        LocalDateTime createTime) {
}
