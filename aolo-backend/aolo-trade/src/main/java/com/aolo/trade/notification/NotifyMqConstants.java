package com.aolo.trade.notification;

/**
 * Phase 4.3：通知 Outbox → RabbitMQ 拓扑与消息头常量（trade 生产端）。
 * 与 notify-service 侧 com.aolo.notify.notification.NotifyMqConstants 保持交换机/队列/路由键/消息头完全一致。
 */
public final class NotifyMqConstants {

    /** 主发布交换机（direct, durable）。 */
    public static final String EXCHANGE = "aolo.notify.exchange";

    /** 主队列路由键。 */
    public static final String ROUTING_KEY = "notify.requested";

    /** 主消费队列（durable）。 */
    public static final String QUEUE = "aolo.notify.requested";

    /** 重试队列路由键。 */
    public static final String RETRY_ROUTING_KEY = "notify.retry";

    /** 重试队列（durable，消息过期后死信回主交换机 notify.requested）。 */
    public static final String RETRY_QUEUE = "aolo.notify.retry";

    /** 死信交换机（direct, durable）。 */
    public static final String DLX_EXCHANGE = "aolo.notify.dlx";

    /** 死信队列路由键。 */
    public static final String DLQ_ROUTING_KEY = "notify.dead";

    /** 死信队列（durable）。 */
    public static final String DLQ_QUEUE = "aolo.notify.dlq";

    /** 消息头：Outbox 事件 ID。 */
    public static final String HEADER_EVENT_ID = "x-event-id";

    private NotifyMqConstants() {
    }
}
