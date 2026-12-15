package com.microservices.api.gateway.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "email_change_verifications")
@Getter
@Setter
@NoArgsConstructor
public class EmailChangeVerification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false, length = 254)
    private String currentEmail;

    @Column(nullable = false, length = 254)
    private String newEmail;

    @Column(nullable = false, length = 64)
    private String codeHash;

    @Column(nullable = false, length = 64)
    private String newEmailCodeHash;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int failedAttempts;

    @Column(nullable = false)
    private int newEmailFailedAttempts;

    @Column(nullable = false)
    private boolean completed;
}
