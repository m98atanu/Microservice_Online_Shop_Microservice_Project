package com.microservices.shoppingservice.model.POJO;

import lombok.Data;

@Data
public class UpdateProductAndInventory {
	private String productName;
	private String productDescription;
	private Double productPrice;
	private Integer quantity;
}
