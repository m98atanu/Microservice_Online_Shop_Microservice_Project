package com.microservices.shoppingservice.externalAPI.productAPI;

import lombok.Data;

@Data
public class UpdatedProduct {
	private String productName;
	private String productDescription;
	private Double productPrice;
}
