package com.payments.system.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/** Operator account for the web console. The password is stored as a BCrypt hash. */
@Entity
@Table(name = "console_users")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ConsoleUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "merchant_id", nullable = false, length = 64)
    private String merchantId;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Override
    public String toString() {
        return "ConsoleUser[" + username + "]";
    }
}
