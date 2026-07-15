package com.smartpay.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import static com.smartpay.platform.MessagingConfig.NOTIFICATIONS_QUEUE;

@Component
@ConditionalOnProperty(name = "app.messaging.rabbit-enabled", havingValue = "true")
public class NotificationConsumer {
    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);

    @RabbitListener(queues = NOTIFICATIONS_QUEUE)
    public void consume(String payload) {
        log.info("Notification event consumed: {}", payload);
    }
}
