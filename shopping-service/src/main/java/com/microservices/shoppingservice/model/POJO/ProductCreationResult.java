package com.microservices.shoppingservice.model.POJO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductCreationResult {
    private int productId;
    private int inventoryId;
    private int quantityAdded;
    private String productName;
    private double productPrice;
}
