package com.aolo.notify.notification;

/**
 * Phase 4.3：通知事件 RabbitMQ 拓扑与消息头常量（notify 消费端）。
 * 与 trade 生产端 com.aolo.trade.notification.NotifyMqConstants 保持交换机/队列/路由键/消息头完全一致。
 */
public final class NotifyMqConstants {

    public static final String EXCHANGE = "aolo.notify.exchange";
    public static final String ROUTING_KEY = "notify.requested";
    public static final String QUEUE = "aolo.notify.requested";
    public static final String RETRY_ROUTING_KEY = "notify.retry";
    public static final String RETRY_QUEUE = "aolo.notify.retry";
    public static final String DLX_EXCHANGE = "aolo.notify.dlx";
    public static final String DLQ_ROUTING_KEY = "notify.dead";
    public static final String DLQ_QUEUE = "aolo.notify.dlq";

    public static final String HEADER_RETRY_COUNT = "x-retry-count";
    public static final String HEADER_EVENT_ID = "x-event-id";
    public static final String HEADER_LAST_ERROR = "x-last-error";
    public static final String HEADER_FAILED_AT = "x-failed-at";

    private NotifyMqConstants() {
    }
}
