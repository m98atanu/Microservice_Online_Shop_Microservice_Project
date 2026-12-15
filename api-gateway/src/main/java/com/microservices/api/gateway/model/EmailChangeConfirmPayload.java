package com.microservices.api.gateway.model;

import lombok.Data;

@Data
public class EmailChangeConfirmPayload {
    private String code;
    private String currentEmailCode;
    private String newEmailCode;
}
