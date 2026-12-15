package com.microservices.shoppingservice.kafka;

import lombok.Data;

@Data
public class ShippingAddress {
    private int doorNo;
    private String streetName;
    private String layout;
    private String city;
    private int pincode;
}
