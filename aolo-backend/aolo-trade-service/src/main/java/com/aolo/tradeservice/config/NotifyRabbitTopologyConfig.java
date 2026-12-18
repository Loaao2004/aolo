package com.aolo.tradeservice.config;

import com.aolo.trade.notification.NotifyMqConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Phase 4.3：通知事件 RabbitMQ 拓扑声明（trade 生产端）。
 * 与 notify-service 侧声明完全一致（同名同参数，幂等）；生产端先连先声明，保证 notify 未启动时消息也能路由进主队列暂存。
 * 仅 app.notify.transport=rabbitmq 时生效；redis-stream 回退模式不创建 Rabbit 连接/声明。
 */
@Configuration
@ConditionalOnProperty(name = "app.notify.transport", havingValue = "rabbitmq")
public class NotifyRabbitTopologyConfig {

    @Bean
    public Declarables notifyMqTopology() {
        DirectExchange exchange = new DirectExchange(NotifyMqConstants.EXCHANGE, true, false);
        DirectExchange dlx = new DirectExchange(NotifyMqConstants.DLX_EXCHANGE, true, false);
        Queue mainQueue = QueueBuilder.durable(NotifyMqConstants.QUEUE)
                .deadLetterExchange(NotifyMqConstants.DLX_EXCHANGE)
                .deadLetterRoutingKey(NotifyMqConstants.DLQ_ROUTING_KEY)
                .build();
        Queue retryQueue = QueueBuilder.durable(NotifyMqConstants.RETRY_QUEUE)
                .deadLetterExchange(NotifyMqConstants.EXCHANGE)
                .deadLetterRoutingKey(NotifyMqConstants.ROUTING_KEY)
                .build();
        Queue dlq = QueueBuilder.durable(NotifyMqConstants.DLQ_QUEUE).build();
        Binding mainBinding = BindingBuilder.bind(mainQueue).to(exchange).with(NotifyMqConstants.ROUTING_KEY);
        Binding retryBinding = BindingBuilder.bind(retryQueue).to(exchange).with(NotifyMqConstants.RETRY_ROUTING_KEY);
        Binding dlqBinding = BindingBuilder.bind(dlq).to(dlx).with(NotifyMqConstants.DLQ_ROUTING_KEY);
        return new Declarables(exchange, dlx, mainQueue, retryQueue, dlq, mainBinding, retryBinding, dlqBinding);
    }
}
