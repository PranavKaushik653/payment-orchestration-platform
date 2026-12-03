package com.payments.system.controller;

import com.payments.system.dto.AccountResponse;
import com.payments.system.dto.WebhookUrlRequest;
import com.payments.system.model.Merchant;
import com.payments.system.security.AuthFilter;
import com.payments.system.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Settings of the caller's own merchant account. */
@RestController
@RequestMapping("/api/v1/console/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accounts;

    @GetMapping
    public AccountResponse get(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant) {
        return accounts.account(merchant.getId());
    }

    @PutMapping("/webhook-url")
    public AccountResponse setWebhookUrl(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                                         @Valid @RequestBody WebhookUrlRequest req) {
        return accounts.updateWebhookUrl(merchant.getId(), req.webhookUrl());
    }

    /** The new key is returned exactly once; the previous key stops working immediately. */
    @PostMapping("/api-key/rotate")
    public Map<String, String> rotateApiKey(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant) {
        AccountService.IssuedKey k = accounts.rotateApiKey(merchant.getId());
        return Map.of("apiKey", k.apiKey(), "prefix", k.prefix(),
                "message", "Store this key now. It cannot be shown again.");
    }
}
