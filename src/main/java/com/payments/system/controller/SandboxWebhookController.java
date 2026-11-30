package com.payments.system.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payments.system.model.Merchant;
import com.payments.system.security.AuthFilter;
import com.payments.system.webhook.SandboxWebhookSink;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/sandbox/webhook-sink")
@RequiredArgsConstructor
public class SandboxWebhookController {

    private final SandboxWebhookSink sink;
    private final ObjectMapper mapper;

    /** Public receiver: lets any HTTP caller (or the dispatcher) deliver webhooks into the sandbox inbox. */
    @PostMapping
    public Map<String, Object> receive(@RequestBody String payload,
                                       @RequestHeader(value = "X-Webhook-Signature", required = false) String signature) {
        String merchantId = "unknown";
        String type = "unknown";
        try {
            JsonNode n = mapper.readTree(payload);
            merchantId = n.path("data").path("merchantId").asText("unknown");
            type = n.path("type").asText("unknown");
        } catch (Exception ignored) { }
        sink.receive(merchantId, type, payload, signature);
        return Map.of("received", true);
    }

    /** Merchant's live inbox (newest first) for the dashboard. */
    @GetMapping
    public List<SandboxWebhookSink.ReceivedWebhook> inbox(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant) {
        return sink.recentFor(merchant.getId());
    }
}
