package com.payments.system.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.system.enums.DeliveryStatus;
import com.payments.system.event.PaymentEvent;
import com.payments.system.exception.PaymentExceptions;
import com.payments.system.model.Merchant;
import com.payments.system.model.WebhookDelivery;
import com.payments.system.repository.MerchantRepository;
import com.payments.system.repository.WebhookDeliveryRepository;
import com.payments.system.security.WebhookUrlPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class WebhookDispatcher {

    public static final String INTERNAL_SINK = "internal:/api/v1/sandbox/webhook-sink";

    public static class DeliveryFailedException extends RuntimeException {
        public DeliveryFailedException(String message) { super(message); }
    }

    private final WebhookDeliveryRepository deliveries;
    private final MerchantRepository merchants;
    private final SandboxWebhookSink sink;
    private final ObjectMapper mapper;
    private final RestClient restClient;
    private final WebhookUrlPolicy urlPolicy;

    public WebhookDispatcher(WebhookDeliveryRepository deliveries, MerchantRepository merchants,
                             SandboxWebhookSink sink, ObjectMapper mapper, WebhookUrlPolicy urlPolicy) {
        this.deliveries = deliveries;
        this.merchants = merchants;
        this.sink = sink;
        this.mapper = mapper;
        this.urlPolicy = urlPolicy;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        f.setReadTimeout(5000);
        this.restClient = RestClient.builder().requestFactory(f).build();
    }

    /** Idempotent per eventId, so Kafka retries update the same delivery row. Throws on failure to trigger retry/DLT. */
    public WebhookDelivery dispatch(PaymentEvent event) {
        Merchant merchant = merchants.findById(event.merchantId())
                .orElseThrow(() -> new IllegalStateException("Unknown merchant " + event.merchantId()));
        WebhookDelivery delivery = deliveries.findByEventId(event.eventId())
                .orElseGet(() -> deliveries.save(newDelivery(event)));
        if (delivery.getStatus() == DeliveryStatus.DELIVERED) return delivery;

        attempt(delivery, merchant);
        if (delivery.getStatus() != DeliveryStatus.DELIVERED) {
            throw new DeliveryFailedException("Webhook " + event.eventId() + " failed: " + delivery.getLastError());
        }
        return delivery;
    }

    /** Manual re-trigger from the dashboard. Never throws on delivery failure; inspect the returned row. */
    public WebhookDelivery replay(UUID deliveryId, String merchantId) {
        WebhookDelivery delivery = deliveries.findByIdAndMerchantId(deliveryId, merchantId)
                .orElseThrow(() -> new PaymentExceptions.NotFoundException("Webhook delivery not found: " + deliveryId));
        Merchant merchant = merchants.findById(delivery.getMerchantId())
                .orElseThrow(() -> new PaymentExceptions.NotFoundException("Merchant not found: " + delivery.getMerchantId()));
        attempt(delivery, merchant);
        return delivery;
    }

    private WebhookDelivery newDelivery(PaymentEvent e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", e.eventId());
        body.put("type", e.eventType());
        body.put("created", e.occurredAt().toString());
        body.put("data", e.data());
        String payload;
        try {
            payload = mapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
        return WebhookDelivery.builder()
                .eventId(e.eventId()).merchantId(e.merchantId()).paymentId(e.paymentId())
                .eventType(e.eventType()).payload(payload).targetUrl(e.targetUrl())
                .build();
    }

    private void attempt(WebhookDelivery d, Merchant merchant) {
        String signature = "sha256=" + WebhookSigner.sign(merchant.getWebhookSecret(), d.getPayload());
        d.setSignature(signature);
        d.setAttemptCount(d.getAttemptCount() + 1);
        try {
            int status;
            if (d.getTargetUrl().startsWith("internal:")) {
                sink.receive(d.getMerchantId(), d.getEventType(), d.getPayload(), signature);
                status = 200;
            } else {
                // Re-validated on every attempt (not only at configuration time) to narrow DNS-rebinding windows.
                urlPolicy.requireSafe(d.getTargetUrl());
                status = restClient.post()
                        .uri(d.getTargetUrl())
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Webhook-Signature", signature)
                        .header("X-Webhook-Event", d.getEventType())
                        .body(d.getPayload())
                        .exchange((request, response) -> response.getStatusCode().value());
            }
            d.setHttpStatus(status);
            if (status >= 200 && status < 300) {
                d.setStatus(DeliveryStatus.DELIVERED);
                d.setDeliveredAt(Instant.now());
                d.setLastError(null);
            } else {
                d.setStatus(DeliveryStatus.FAILED);
                d.setLastError("HTTP " + status);
            }
        } catch (Exception ex) {
            d.setHttpStatus(null);
            d.setStatus(DeliveryStatus.FAILED);
            String msg = String.valueOf(ex.getMessage());
            d.setLastError(msg.length() > 500 ? msg.substring(0, 500) : msg);
        }
        deliveries.save(d);
    }
}