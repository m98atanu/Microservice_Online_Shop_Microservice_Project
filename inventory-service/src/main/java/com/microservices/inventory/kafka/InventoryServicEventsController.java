package com.microservices.inventory.kafka;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.microservices.inventory.service.InventoryService;
import com.microservices.order.model.OrderEntity;

@Component
public class InventoryServicEventsController {
	
	@Autowired
	InventoryService inventoryService;
	
	@Autowired
	KafkaTemplate<String, OrderEntity> kafkaPayment;
	
	@Autowired
	KafkaTemplate<String, OrderEntity> kafkaOrder;
	@Autowired KafkaTemplate<String, OrderEntity> kafkaShoppingService;
	
	@KafkaListener(topics = "new-inventory", groupId = "inventory-group")
	public void checkInventory(OrderEntity newOrder) {
		String attemptId = attemptId(newOrder);
		var result = inventoryService.reserveOrderInventory(newOrder.getOrderId(), attemptId, newOrder.getLineItems());
		switch (result) {
			case RESERVED, ALREADY_RESERVED -> kafkaPayment.send("new-payment", newOrder);
			case ALREADY_COMMITTED -> kafkaShoppingService.send("order-success", newOrder);
			case REJECTED, ALREADY_REJECTED, ALREADY_RELEASED, ALREADY_FINALIZED -> kafkaOrder.send("reverse-order", newOrder);
			default -> throw new IllegalStateException("Unexpected reservation result: " + result);
		}
	}
	
	@KafkaListener(topics = "payment-failed", groupId = "inventory-reverse-group")
	public void reverseUpdateInventory(OrderEntity newOrder) {
		var result = inventoryService.releaseOrderInventory(newOrder.getOrderId(), attemptId(newOrder));
		if (result == InventoryService.ReservationResult.RELEASED
				|| result == InventoryService.ReservationResult.ALREADY_RELEASED) {
			kafkaOrder.send("reverse-order", newOrder);
		}
	}

	@KafkaListener(topics = "payment-approved", groupId = "inventory-commit-group")
	public void commitPayment(OrderEntity approvedOrder) {
		var result = inventoryService.commitOrderInventory(approvedOrder.getOrderId(), attemptId(approvedOrder));
		if (result == InventoryService.ReservationResult.COMMITTED
				|| result == InventoryService.ReservationResult.ALREADY_COMMITTED) {
			kafkaShoppingService.send("order-success", approvedOrder);
		} else if (result == InventoryService.ReservationResult.ALREADY_FINALIZED
				|| result == InventoryService.ReservationResult.ALREADY_RELEASED
				|| result == InventoryService.ReservationResult.ALREADY_REJECTED) {
			kafkaOrder.send("reverse-order", approvedOrder);
		}
	}

	private String attemptId(OrderEntity order) {
		return order.getPaymentAttemptId() == null || order.getPaymentAttemptId().isBlank()
				? "legacy-order-" + order.getOrderId() : order.getPaymentAttemptId();
	}
}
