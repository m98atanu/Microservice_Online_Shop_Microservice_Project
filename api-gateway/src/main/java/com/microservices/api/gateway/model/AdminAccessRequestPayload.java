package com.microservices.api.gateway.model;

import lombok.Data;

@Data
public class AdminAccessRequestPayload {
    private String email;
    private String password;
    private String reason;
}
