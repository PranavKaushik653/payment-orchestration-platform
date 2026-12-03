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

    /** Authenticated receiver. The inbox owner is the caller's merchant, never a value taken from the payload. */
    @PostMapping
    public Map<String, Object> receive(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                                       @RequestBody String payload,
                                       @RequestHeader(value = "X-Webhook-Signature", required = false) String signature) {
        String type = "unknown";
        try {
            JsonNode n = mapper.readTree(payload);
            type = n.path("type").asText("unknown");
        } catch (Exception ignored) { }
        sink.receive(merchant.getId(), type, payload, signature);
        return Map.of("received", true);
    }

    /** The merchant's own live inbox (newest first). */
    @GetMapping
    public List<SandboxWebhookSink.ReceivedWebhook> inbox(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant) {
        return sink.recentFor(merchant.getId());
    }
}
