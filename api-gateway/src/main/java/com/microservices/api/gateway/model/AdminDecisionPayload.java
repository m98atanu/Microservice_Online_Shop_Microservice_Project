package com.microservices.api.gateway.model;

import lombok.Data;

@Data
public class AdminDecisionPayload {
    private String token;
    private boolean approved;
}
