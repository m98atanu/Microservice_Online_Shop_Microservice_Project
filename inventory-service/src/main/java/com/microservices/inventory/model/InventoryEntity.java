package com.microservices.inventory.model;

import jakarta.annotation.Nonnull;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@NoArgsConstructor
public class InventoryEntity {
	@Id
	@GeneratedValue
	private int inventoryId;
	
	@Nonnull
	@Column(nullable = false, unique = true)
	private int productId;
	private int quantity;
}
