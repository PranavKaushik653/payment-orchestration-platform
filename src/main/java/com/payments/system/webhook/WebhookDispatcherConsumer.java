package com.payments.system.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.system.enums.DeliveryStatus;
import com.payments.system.event.PaymentEvent;
import com.payments.system.repository.WebhookDeliveryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class WebhookDispatcherConsumer {

    private final WebhookDispatcher dispatcher;
    private final WebhookDeliveryRepository deliveries;
    private final ObjectMapper mapper;

    /** A thrown exception triggers the DefaultErrorHandler: 3 retries, then payment.events.dlt. */
    @KafkaListener(topics = "payment.events", groupId = "webhook-dispatcher")
    public void onEvent(String message) throws Exception {
        PaymentEvent event = mapper.readValue(message, PaymentEvent.class);
        dispatcher.dispatch(event);
    }

    @KafkaListener(topics = "payment.events.dlt", groupId = "webhook-dlt")
    public void onDeadLetter(String message) throws Exception {
        PaymentEvent event = mapper.readValue(message, PaymentEvent.class);
        deliveries.findByEventId(event.eventId()).ifPresent(d -> {
            d.setStatus(DeliveryStatus.DEAD_LETTERED);
            deliveries.save(d);
            log.error("Webhook {} dead-lettered; replay via admin API", event.eventId());
        });
    }
}
