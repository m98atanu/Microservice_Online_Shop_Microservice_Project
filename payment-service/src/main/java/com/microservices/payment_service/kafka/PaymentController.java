package com.microservices.payment_service.kafka;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import com.microservices.order.model.OrderEntity;
import com.microservices.shoppingservice.kafka.PaymentCancellationEvent;

@RestController
public class PaymentController {
	private static final Logger log = LoggerFactory.getLogger(PaymentController.class);
	@Value("${payment.confirmation-window-ms:3000}")
	private long confirmationWindowMillis;
	private final ConcurrentMap<String, CompletableFuture<Boolean>> cancellations = new ConcurrentHashMap<>();
	
	@Autowired
	KafkaTemplate<String, OrderEntity> kafkaInventoryService;
	
	//event triggered by Inventory service
	@KafkaListener(topics = "new-payment", groupId = "payment-group")
	public void doPayment(OrderEntity newOrder) {
		String attemptId = newOrder.getPaymentAttemptId();
		CompletableFuture<Boolean> cancellation = attemptId == null ? null
				: cancellations.computeIfAbsent(attemptId, ignored -> new CompletableFuture<>());
		long waitMillis = newOrder.getPaymentConfirmationExpiresAtMillis() > 0
				? Math.max(0, newOrder.getPaymentConfirmationExpiresAtMillis() + 1000 - System.currentTimeMillis())
				: confirmationWindowMillis;
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(waitMillis);
		while (cancellation != null && !cancellation.isDone() && System.nanoTime() < deadline) {
			try {
				Thread.sleep(Math.min(50, Math.max(1, confirmationWindowMillis)));
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				break;
			}
		}
		boolean approved = cancellation == null || (!Boolean.TRUE.equals(cancellation.getNow(false))
				&& cancellation.complete(false));
		if (attemptId != null) cancellations.remove(attemptId, cancellation);
		if (approved && !Thread.currentThread().isInterrupted()) {
			//good
			log.info("Payment approved for orderId={} customerId={} attemptId={}", newOrder.getOrderId(), newOrder.getCustomerId(), attemptId);
			kafkaInventoryService.send("payment-approved", newOrder);
			
		}else {
			//compensate
			log.warn("Payment cancelled or declined for orderId={} customerId={} attemptId={}", newOrder.getOrderId(), newOrder.getCustomerId(), attemptId);
			kafkaInventoryService.send("payment-failed", newOrder); //will be listen from Inventory
		}
	}

	@KafkaListener(topics = "payment-cancel-requested", groupId = "payment-cancellation-group")
	public void cancelPayment(PaymentCancellationEvent event) {
		if (event == null || event.getPaymentAttemptId() == null
				|| System.currentTimeMillis() > event.getExpiresAtEpochMillis()) return;
		CompletableFuture<Boolean> cancellation = cancellations.computeIfAbsent(
				event.getPaymentAttemptId(), ignored -> new CompletableFuture<>());
		boolean accepted = cancellation.complete(true);
		if (accepted) log.info("Payment cancellation registered attemptId={}", event.getPaymentAttemptId());
	}
}
