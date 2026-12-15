package com.microservices.order.model;

import jakarta.persistence.Embeddable;
import lombok.Data;
import lombok.NoArgsConstructor;

@Embeddable
@Data
@NoArgsConstructor
public class ShippingAddress {
    private int shippingDoorNo;
    private String shippingStreetName;
    private String shippingLayout;
    private String shippingCity;
    private int shippingPincode;
}
