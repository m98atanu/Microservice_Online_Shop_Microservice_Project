package com.microservices.order.model;

import java.util.List;

import jakarta.annotation.Nullable;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@NoArgsConstructor
public class OrderEntity {
	@Id
	@GeneratedValue
	private int orderId;
	@Nullable
	private int customerId;
	private String paymentAttemptId;
	private long paymentConfirmationExpiresAtMillis;
	@OneToMany(cascade = CascadeType.ALL)
	private List<LineItem> lineItems;
	@jakarta.persistence.Embedded
	private ShippingAddress shippingAddress;

}
