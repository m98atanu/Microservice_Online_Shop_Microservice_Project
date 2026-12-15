package com.microservices.shoppingservice.externalAPI.orderAPI;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class ShippingAddress {
	private int shippingDoorNo;
	private String shippingStreetName;
	private String shippingLayout;
	private String shippingCity;
	private int shippingPincode;
}
