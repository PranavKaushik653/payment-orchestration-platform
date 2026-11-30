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

    @Column(name = "secret_key", nullable = false, unique = true, length = 128)
    private String secretKey;

    @Column(name = "is_admin", nullable = false)
    private boolean admin;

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
