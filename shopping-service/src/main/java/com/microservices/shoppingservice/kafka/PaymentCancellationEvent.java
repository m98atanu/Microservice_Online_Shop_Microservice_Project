package com.microservices.shoppingservice.kafka;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentCancellationEvent {
	private String paymentAttemptId;
	private long expiresAtEpochMillis;
}
