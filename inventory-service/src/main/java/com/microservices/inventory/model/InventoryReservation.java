package com.microservices.inventory.model;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "inventory_payment_reservations")
@Getter @Setter @NoArgsConstructor
public class InventoryReservation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private long id;
    @Column(nullable = false) private int orderId;
    @Column(nullable = false, unique = true, length = 64) private String paymentAttemptId;
    @Column(nullable = false, length = 20) private String status;
    @Column(nullable = false) private Instant updatedAt;
}
