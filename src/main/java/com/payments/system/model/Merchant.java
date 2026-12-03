package com.payments.system.model;


import com.payments.system.enums.PaymentMethod;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "merchants")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Merchant {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(name = "public_key", nullable = false, unique = true, length = 128)
    private String publicKey;

    /** SHA-256 of the secret API key. The key itself is never stored; null until one is generated. */
    @Column(name = "secret_key_hash", unique = true, length = 64)
    private String secretKeyHash;

    /** Non-secret display prefix of the current key, e.g. "sk_test_AbCd1234". */
    @Column(name = "secret_key_prefix", length = 32)
    private String secretKeyPrefix;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "merchant_payment_methods", joinColumns = @JoinColumn(name = "merchant_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20)
    @Builder.Default
    private Set<PaymentMethod> allowedMethods = new HashSet<>();

    @Column(name = "webhook_url", length = 1024)
    private String webhookUrl;

    @Column(name = "webhook_secret", nullable = false, length = 128)
    private String webhookSecret;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;
}
