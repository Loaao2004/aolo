package com.aolo.notify.notification;

import com.aolo.notify.config.NotifyMqProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;

/**
 * 通知域 RabbitMQ 消费者（Phase 4.3 主路径，app.notify.transport=rabbitmq 时生效）：
 * <ul>
 *   <li>手动 ACK；共享处理器幂等落库（dedupe_key）+ 发布 aolo:notify:push 推送 WS；</li>
 *   <li>INSERTED / DUPLICATE / INVALID / IGNORED → 直接 ACK；</li>
 *   <li>ERROR（落库异常）：重试次数（消息头 x-retry-count）小于 max-retries 时发布到重试队列
 *       aolo.notify.retry（消息级 expiration=retryDelayMs，到期死信回主队列）并 ACK 原消息；
 *       重试耗尽后发布到死信队列 aolo.notify.dlq（保留 x-retry-count/x-last-error/x-failed-at）并 ACK；</li>
 *   <li>重试/死信发布本身失败时不 ACK，原消息 basicNack requeue 由 broker 重投（幂等兜底）。</li>
 * </ul>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.notify.transport", havingValue = "rabbitmq")
public class RabbitNotificationEventConsumer {

    private static final String METRIC_PREFIX = "aolo.notify.mq";
    private static final long CONFIRM_TIMEOUT_MS = 5000L;
    private static final int MAX_ERROR_LENGTH = 480;

    private final NotificationEventProcessor processor;
    private final ObjectMapper objectMapper;
    private final RabbitTemplate rabbitTemplate;
    private final NotifyMqProperties properties;
    private final MeterRegistry meterRegistry;

    public RabbitNotificationEventConsumer(NotificationEventProcessor processor,
                                           ObjectMapper objectMapper,
                                           RabbitTemplate rabbitTemplate,
                                           NotifyMqProperties properties,
                                           MeterRegistry meterRegistry) {
        this.processor = processor;
        this.objectMapper = objectMapper;
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
        this.meterRegistry = meterRegistry;
    }

    @RabbitListener(queues = NotifyMqConstants.QUEUE, containerFactory = "notifyRabbitListenerContainerFactory")
    public void onMessage(Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        NotificationEventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(message.getBody(), NotificationEventEnvelope.class);
        } catch (Exception e) {
            log.warn("通知 MQ 消息解析失败，丢弃: err={}", e.getMessage());
            meterRegistry.counter(METRIC_PREFIX + ".consumed", "result", "invalid").increment();
            channel.basicAck(deliveryTag, false);
            return;
        }
        if (envelope == null || isBlank(envelope.eventId()) || isBlank(envelope.eventType())) {
            log.warn("通知 MQ 消息缺少 eventId/eventType，丢弃");
            meterRegistry.counter(METRIC_PREFIX + ".consumed", "result", "invalid").increment();
            channel.basicAck(deliveryTag, false);
            return;
        }
        int retryCount = readRetryCount(message);
        NotificationEventProcessor.Result result = processor.process(
                envelope.eventId(), envelope.eventType(), envelope.payload(), METRIC_PREFIX);
        switch (result.outcome()) {
            case INSERTED, DUPLICATE, INVALID, IGNORED -> channel.basicAck(deliveryTag, false);
            case ERROR -> handleFailure(channel, deliveryTag, envelope, retryCount, result.errorMessage(), message.getBody());
        }
    }

    private void handleFailure(Channel channel, long deliveryTag, NotificationEventEnvelope envelope,
                               int retryCount, String error, byte[] body) throws IOException {
        try {
            int maxRetries = Math.max(0, properties.getMaxRetries());
            if (retryCount < maxRetries) {
                int nextRetry = retryCount + 1;
                publishRetry(envelope, nextRetry, error, body);
                channel.basicAck(deliveryTag, false);
                meterRegistry.counter(METRIC_PREFIX + ".retry").increment();
                log.warn("通知 MQ 消费失败，进入重试队列: eventId={}, retry={}/{}, err={}",
                        envelope.eventId(), nextRetry, maxRetries, truncate(error));
            } else {
                publishDlq(envelope, retryCount, error, body);
                channel.basicAck(deliveryTag, false);
                meterRegistry.counter(METRIC_PREFIX + ".dlq").increment();
                log.error("通知 MQ 消费重试耗尽，转入死信队列: eventId={}, retryCount={}, err={}",
                        envelope.eventId(), retryCount, truncate(error));
            }
        } catch (Exception publishError) {
            log.error("通知 MQ 重试/死信发布失败，原消息重新入队: eventId={}, err={}",
                    envelope.eventId(), publishError.toString());
            try {
                channel.basicNack(deliveryTag, false, true);
            } catch (IOException ignored) {
                // channel 已断开时由 broker 重新投递
            }
        }
    }

    private void publishRetry(NotificationEventEnvelope envelope, int nextRetry, String error, byte[] body) {
        MessageProperties props = baseProperties(envelope.eventId());
        props.setExpiration(String.valueOf(Math.max(100L, properties.getRetryDelayMs())));
        props.setHeader(NotifyMqConstants.HEADER_RETRY_COUNT, nextRetry);
        props.setHeader(NotifyMqConstants.HEADER_LAST_ERROR, truncate(error));
        Message retryMessage = new Message(body, props);
        rabbitTemplate.invoke(operations -> {
            operations.send(NotifyMqConstants.EXCHANGE, NotifyMqConstants.RETRY_ROUTING_KEY, retryMessage);
            operations.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
            return null;
        });
    }

    private void publishDlq(NotificationEventEnvelope envelope, int retryCount, String error, byte[] body) {
        MessageProperties props = baseProperties(envelope.eventId());
        props.setHeader(NotifyMqConstants.HEADER_RETRY_COUNT, retryCount);
        props.setHeader(NotifyMqConstants.HEADER_LAST_ERROR, truncate(error));
        props.setHeader(NotifyMqConstants.HEADER_FAILED_AT, OffsetDateTime.now().toString());
        Message dlqMessage = new Message(body, props);
        rabbitTemplate.invoke(operations -> {
            operations.send(NotifyMqConstants.DLX_EXCHANGE, NotifyMqConstants.DLQ_ROUTING_KEY, dlqMessage);
            operations.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
            return null;
        });
    }

    private MessageProperties baseProperties(String eventId) {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding(StandardCharsets.UTF_8.name());
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        props.setMessageId(eventId);
        props.setHeader(NotifyMqConstants.HEADER_EVENT_ID, eventId);
        return props;
    }

    private int readRetryCount(Message message) {
        Object value = message.getMessageProperties().getHeader(NotifyMqConstants.HEADER_RETRY_COUNT);
        if (value instanceof Number number) {
            return Math.max(0, number.intValue());
        }
        if (value instanceof String text) {
            try {
                return Math.max(0, Integer.parseInt(text.trim()));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() > MAX_ERROR_LENGTH ? value.substring(0, MAX_ERROR_LENGTH) : value;
    }

    public record NotificationEventEnvelope(String eventId, String eventType, String payload, String createdAt) {
    }
}
