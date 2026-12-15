package com.microservices.shoppingservice.model.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Entity
@Data
@NoArgsConstructor
public class CheckoutStatusEntity {
    @Id
    private int customerId;
    private int orderId;
    private String status;
    private String message;
    private String paymentAttemptId;
    private Instant cancellationExpiresAt;
    @Column(nullable = true)
    private Instant updatedAt;
}
