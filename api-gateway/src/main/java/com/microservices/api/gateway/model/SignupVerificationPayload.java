package com.microservices.api.gateway.model;

import lombok.Data;

@Data
public class SignupVerificationPayload {
    private String email;
    private String password;
    private String customerName;
    private String reason;
    private String code;
}
