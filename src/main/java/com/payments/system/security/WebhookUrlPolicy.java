package com.payments.system.security;

import com.payments.system.exception.PaymentExceptions.InvalidRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/** Configured SSRF policy for webhook targets. See {@link WebhookUrlValidator}. */
@Component
public class WebhookUrlPolicy {

    private final WebhookUrlValidator validator;

    public WebhookUrlPolicy(@Value("${app.webhook.allow-http:false}") boolean allowHttp,
                            @Value("${app.webhook.allow-private-hosts:false}") boolean allowPrivateHosts,
                            @Value("${app.webhook.allowed-hosts:}") String allowedHosts) {
        this.validator = new WebhookUrlValidator(allowHttp, allowPrivateHosts, Arrays.asList(allowedHosts.split(",")));
    }

    /** @throws InvalidRequestException (HTTP 400) if the URL is not a safe webhook target */
    public void requireSafe(String url) {
        try {
            validator.validate(url);
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException(e.getMessage());
        }
    }
}
