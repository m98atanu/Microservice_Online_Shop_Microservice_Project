package com.microservices.shoppingservice.externalAPI.orderAPI;

import java.util.List;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class OrderEntity {
	private int orderId;
	private int customerId;
	private List<LineItem> lineItems;
	private ShippingAddress shippingAddress;

}
