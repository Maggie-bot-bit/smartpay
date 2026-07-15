package com.smartpay.platform;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "app.messaging.rabbit-enabled", havingValue = "true")
public class MessagingConfig {
    public static final String EVENTS_EXCHANGE = "smartpay.events";
    public static final String NOTIFICATIONS_QUEUE = "smartpay.notifications";

    @Bean
    public TopicExchange smartpayEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public Queue smartpayNotificationsQueue() {
        return new Queue(NOTIFICATIONS_QUEUE, true);
    }

    @Bean
    public Binding smartpayNotificationsBinding(TopicExchange smartpayEventsExchange, Queue smartpayNotificationsQueue) {
        return BindingBuilder.bind(smartpayNotificationsQueue)
                .to(smartpayEventsExchange)
                .with("transfer.*");
    }
}
