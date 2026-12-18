package com.aolo.notify.config;

import com.aolo.notify.notification.NotifyMqConstants;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Phase 4.3：notify RabbitMQ 消费端配置（仅 app.notify.transport=rabbitmq 生效）。
 * 声明与 trade 生产端一致的拓扑（同名同参数幂等），并创建手动 ACK 的监听容器工厂。
 */
@Configuration
@ConditionalOnProperty(name = "app.notify.transport", havingValue = "rabbitmq")
@EnableConfigurationProperties(NotifyMqProperties.class)
public class NotifyRabbitConfig {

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

    @Bean
    public SimpleRabbitListenerContainerFactory notifyRabbitListenerContainerFactory(
            ConnectionFactory connectionFactory, NotifyMqProperties properties) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setPrefetchCount(Math.max(1, properties.getPrefetch()));
        factory.setMissingQueuesFatal(false);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
}
