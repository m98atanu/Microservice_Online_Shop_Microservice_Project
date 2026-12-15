package com.microservices.shoppingservice.model.POJO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutSubmission {
	private String message;
	private long cancellationExpiresAtEpochMillis;
}
