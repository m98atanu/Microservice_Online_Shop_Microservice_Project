package com.microservices.api.gateway.entity;

import java.time.Instant;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "signup_verifications")
@Getter @Setter @NoArgsConstructor
public class SignupVerification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = false, length = 254) private String email;
    @Column(nullable = false, length = 16) private String accountType;
    @Column(nullable = false, length = 64) private String codeHash;
    @Column(nullable = false, length = 100) private String passwordHash;
    @Column(length = 200) private String customerName;
    @Column(length = 2000) private String adminReason;
    @Column(nullable = false) private Instant createdAt;
    @Column(nullable = false) private Instant expiresAt;
    @Column(nullable = false) private int failedAttempts;
}
