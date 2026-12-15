package com.microservices.api.gateway.model;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AccountProfileResponse {
    private String email;
    private String role;
}
