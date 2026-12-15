package com.microservices.inventory.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "inventory_reservation_lines", indexes = @Index(name = "idx_reservation_line_order", columnList = "orderId"))
@Getter @Setter @NoArgsConstructor
public class InventoryReservationLine {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private long id;
    @Column(nullable = false) private int orderId;
    @Column(nullable = false) private int productId;
    @Column(nullable = false) private int quantity;
}
