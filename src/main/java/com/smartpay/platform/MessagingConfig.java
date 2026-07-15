package com.smartpay.platform;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "app.messaging.rabbit-enabled", havingValue = "true")
public class MessagingConfig {
    public static final String EVENTS_EXCHANGE = "smartpay.events";
    public static final String NOTIFICATIONS_QUEUE = "smartpay.notifications";
    public static final String NOTIFICATIONS_DLX = "smartpay.notifications.dlx";
    public static final String NOTIFICATIONS_DLQ = "smartpay.notifications.dlq";

    @Bean
    public TopicExchange smartpayEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public Queue smartpayNotificationsQueue() {
        return QueueBuilder.durable(NOTIFICATIONS_QUEUE)
                .deadLetterExchange(NOTIFICATIONS_DLX)
                .deadLetterRoutingKey("notification.failed")
                .build();
    }

    @Bean
    public DirectExchange smartpayNotificationsDlx() {
        return new DirectExchange(NOTIFICATIONS_DLX, true, false);
    }

    @Bean
    public Queue smartpayNotificationsDlq() {
        return new Queue(NOTIFICATIONS_DLQ, true);
    }

    @Bean
    public Binding smartpayNotificationsBinding(TopicExchange smartpayEventsExchange, Queue smartpayNotificationsQueue) {
        return BindingBuilder.bind(smartpayNotificationsQueue)
                .to(smartpayEventsExchange)
                .with("#");
    }

    @Bean
    public Binding smartpayNotificationsDlqBinding(DirectExchange smartpayNotificationsDlx, Queue smartpayNotificationsDlq) {
        return BindingBuilder.bind(smartpayNotificationsDlq)
                .to(smartpayNotificationsDlx)
                .with("notification.failed");
    }
}
