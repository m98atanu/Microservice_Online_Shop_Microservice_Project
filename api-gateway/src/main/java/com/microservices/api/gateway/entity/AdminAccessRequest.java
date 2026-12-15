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
@Table(name = "admin_access_requests")
@Getter
@Setter
@NoArgsConstructor
public class AdminAccessRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false, length = 254)
    private String requesterEmail;

    @Column(nullable = false, length = 2000)
    private String reason;

    @Column(length = 100)
    private String passwordHash;

    @Column(length = 64, unique = true)
    private String decisionTokenHash;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;
}
