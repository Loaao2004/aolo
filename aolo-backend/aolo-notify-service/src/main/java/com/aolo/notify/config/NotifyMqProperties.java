package com.aolo.notify.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Phase 4.3：notify RabbitMQ 消费/重试/DLQ 配置（前缀 app.notify.mq）。
 */
@Data
@ConfigurationProperties(prefix = "app.notify.mq")
public class NotifyMqProperties {

    /** 消费失败进入重试队列后的延迟（毫秒，消息级 expiration，到期死信回主队列）。 */
    private long retryDelayMs = 2000L;

    /** 最大重试次数（不含首次投递；默认 3 次重试耗尽后转入 DLQ）。 */
    private int maxRetries = 3;

    /** 消费者预取数量（prefetch）。 */
    private int prefetch = 20;
}
