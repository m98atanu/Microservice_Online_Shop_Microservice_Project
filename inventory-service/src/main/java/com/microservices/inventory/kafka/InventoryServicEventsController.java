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
		var result = inventoryService.reserveOrderInventory(newOrder.getOrderId(), newOrder.getLineItems());
		switch (result) {
			case RESERVED, ALREADY_RESERVED -> kafkaPayment.send("new-payment", newOrder);
			case REJECTED, ALREADY_REJECTED -> kafkaOrder.send("reverse-order", newOrder);
			case ALREADY_FINALIZED -> { }
			default -> throw new IllegalStateException("Unexpected reservation result: " + result);
		}
	}
	
	@KafkaListener(topics = "payment-failed", groupId = "inventory-reverse-group")
	public void reverseUpdateInventory(OrderEntity newOrder) {
		var result = inventoryService.releaseOrderInventory(newOrder.getOrderId());
		if (result == InventoryService.ReservationResult.RELEASED
				|| result == InventoryService.ReservationResult.ALREADY_RELEASED) {
			kafkaOrder.send("reverse-order", newOrder);
		}
	}

	@KafkaListener(topics = "payment-approved", groupId = "inventory-commit-group")
	public void commitPayment(OrderEntity approvedOrder) {
		var result = inventoryService.commitOrderInventory(approvedOrder.getOrderId());
		if (result == InventoryService.ReservationResult.COMMITTED
				|| result == InventoryService.ReservationResult.ALREADY_COMMITTED) {
			kafkaShoppingService.send("order-success", approvedOrder);
		}
	}
}
