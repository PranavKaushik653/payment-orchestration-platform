package com.payments.system.service;

import com.payments.system.dto.AccountResponse;
import com.payments.system.enums.PaymentMethod;
import com.payments.system.exception.PaymentExceptions.ConflictException;
import com.payments.system.exception.PaymentExceptions.ForbiddenException;
import com.payments.system.exception.PaymentExceptions.InvalidRequestException;
import com.payments.system.exception.PaymentExceptions.NotFoundException;
import com.payments.system.model.ConsoleUser;
import com.payments.system.model.Merchant;
import com.payments.system.repository.ConsoleUserRepository;
import com.payments.system.repository.MerchantRepository;
import com.payments.system.security.ApiKeys;
import com.payments.system.security.PasswordPolicy;
import com.payments.system.security.WebhookUrlPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;

/** Sign-up (one user + one private merchant account) and per-account settings. */
@Service
@RequiredArgsConstructor
public class AccountService {

    public record IssuedKey(String apiKey, String prefix) {}

    private final MerchantRepository merchants;
    private final ConsoleUserRepository users;
    private final PasswordEncoder encoder;
    private final WebhookUrlPolicy webhookUrlPolicy;

    @Value("${app.signup.enabled:true}")
    private boolean signupEnabled;

    /** Creates the user and a brand-new merchant that only that user can access. */
    @Transactional
    public ConsoleUser signup(String rawUsername, String password, String businessName) {
        if (!signupEnabled) throw new ForbiddenException("Sign-ups are currently disabled.");
        String username = rawUsername.trim().toLowerCase(Locale.ROOT);
        String violation = PasswordPolicy.violation(username, password);
        if (violation != null) throw new InvalidRequestException(violation);
        if (users.existsByUsername(username)) throw new ConflictException("An account with this username already exists.");

        Merchant merchant = merchants.save(Merchant.builder()
                .id(ApiKeys.newMerchantId())
                .name(businessName.trim())
                .publicKey(ApiKeys.newPublicKey())
                .allowedMethods(new HashSet<>(EnumSet.allOf(PaymentMethod.class)))
                .webhookSecret(ApiKeys.newWebhookSecret())
                .build());
        try {
            return users.saveAndFlush(ConsoleUser.builder()
                    .username(username)
                    .passwordHash(encoder.encode(password))
                    .merchantId(merchant.getId())
                    .build());
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("An account with this username already exists.");
        }
    }

    @Transactional(readOnly = true)
    public AccountResponse account(String merchantId) {
        return toResponse(load(merchantId));
    }

    /** Generates a new secret key and invalidates the previous one. The plaintext key is returned once and never stored. */
    @Transactional
    public IssuedKey rotateApiKey(String merchantId) {
        Merchant m = load(merchantId);
        String key = ApiKeys.newSecretKey();
        m.setSecretKeyHash(ApiKeys.hash(key));
        m.setSecretKeyPrefix(ApiKeys.prefix(key));
        merchants.save(m);
        return new IssuedKey(key, m.getSecretKeyPrefix());
    }

    @Transactional
    public AccountResponse updateWebhookUrl(String merchantId, String url) {
        Merchant m = load(merchantId);
        if (url == null || url.isBlank()) {
            m.setWebhookUrl(null);
        } else {
            webhookUrlPolicy.requireSafe(url.trim());
            m.setWebhookUrl(url.trim());
        }
        return toResponse(merchants.save(m));
    }

    private Merchant load(String merchantId) {
        return merchants.findById(merchantId).orElseThrow(() -> new NotFoundException("Account not found"));
    }

    private AccountResponse toResponse(Merchant m) {
        return new AccountResponse(m.getId(), m.getName(), m.getPublicKey(), m.getSecretKeyPrefix(),
                m.getWebhookUrl(), m.getWebhookSecret(),
                m.getAllowedMethods().stream().sorted(Comparator.naturalOrder()).toList());
    }
}
