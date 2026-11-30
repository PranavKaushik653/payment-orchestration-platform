package com.payments.system.webhook;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

@Component
public class SandboxWebhookSink {

    public record ReceivedWebhook(String merchantId, String eventType, String payload,
                                  String signature, Instant receivedAt) {}

    private static final int MAX = 200;
    private final Deque<ReceivedWebhook> received = new ConcurrentLinkedDeque<>();

    public void receive(String merchantId, String eventType, String payload, String signature) {
        received.addFirst(new ReceivedWebhook(merchantId, eventType, payload, signature, Instant.now()));
        while (received.size() > MAX) received.pollLast();
    }

    /** Newest first. */
    public List<ReceivedWebhook> recentFor(String merchantId) {
        return received.stream().filter(w -> merchantId.equals(w.merchantId())).toList();
    }
}