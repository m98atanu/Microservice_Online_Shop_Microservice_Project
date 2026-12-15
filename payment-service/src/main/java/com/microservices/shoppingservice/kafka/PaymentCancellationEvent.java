package com.microservices.shoppingservice.kafka;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class PaymentCancellationEvent {
	private String paymentAttemptId;
	private long expiresAtEpochMillis;
}
