package com.microservices.demo.DTO;

import lombok.Data;

@Data
public class CustomerEmailUpdate {
    private String currentEmail;
    private String newEmail;
}
