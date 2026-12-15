package com.microservices.shoppingservice.externalAPI.customerAPI;

import lombok.Data;

@Data
public class CustomerAddressUpdate {
    private CustomerAddress customerShippingAddress;
}
