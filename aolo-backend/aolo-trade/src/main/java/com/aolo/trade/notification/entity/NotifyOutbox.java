package com.aolo.trade.notification.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通知事件发件箱（Phase 3.2 / Phase 4.3）：与业务表同库同事务写入，由投递器中继到消息队列
 * （RabbitMQ 默认 / Redis Stream 回退；表结构与状态语义不变）。
 */
@Data
@TableName("notify_outbox")
public class NotifyOutbox {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String eventId;

    /** 例如 NOTIFICATION_REQUESTED */
    private String eventType;

    /** 去重键（与通知 dedupe_key 同口径，唯一） */
    private String dedupeKey;

    /** 事件载荷 JSON */
    private String payload;

    /** NEW / SENT / FAILED */
    private String status;

    private Integer retryCount;

    private LocalDateTime nextRetryAt;

    private String lastError;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime sentAt;
}
