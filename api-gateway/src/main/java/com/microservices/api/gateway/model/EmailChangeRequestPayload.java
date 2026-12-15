package com.microservices.api.gateway.model;

import lombok.Data;

@Data
public class EmailChangeRequestPayload {
    private String newEmail;
}
