package com.microservices.shoppingservice.model.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Column;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "customer_order_mapping_v2", uniqueConstraints = @UniqueConstraint(columnNames = {"customer_id", "order_id"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerAndOrderEntity {
	@Id
	@GeneratedValue
	private int mappingId;
	@Column(name = "customer_id", nullable = false)
	private int customerId;
	@Column(name = "order_id", nullable = false)
	private int orderId;
	private String status;
}
