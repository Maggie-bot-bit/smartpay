package com.smartpay.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import static com.smartpay.platform.MessagingConfig.EVENTS_EXCHANGE;

@Component
@ConditionalOnProperty(name = "app.messaging.rabbit-enabled", havingValue = "true")
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final OutboxEventRepository events;
    private final RabbitTemplate rabbitTemplate;

    public OutboxPublisher(OutboxEventRepository events, RabbitTemplate rabbitTemplate) {
        this.events = events;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${OUTBOX_PUBLISH_DELAY_MS:5000}")
    @Transactional
    public void publishPendingEvents() {
        for (OutboxEvent event : events.findTop50ByPublishedFalseOrderByCreatedAtAsc()) {
            try {
                rabbitTemplate.convertAndSend(EVENTS_EXCHANGE, event.getEventType(), event.getPayload());
                event.setPublished(true);
            } catch (AmqpException ex) {
                log.debug("RabbitMQ unavailable; outbox event {} will be retried", event.getId());
                return;
            }
        }
    }
}
