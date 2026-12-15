package com.microservices.shoppingservice.kafka;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.microservices.order.model.OrderEntity;
import com.microservices.shoppingservice.externalAPI.cartAPI.CartServiceEndpoints;
import com.microservices.shoppingservice.model.entity.CheckoutStatusEntity;
import com.microservices.shoppingservice.model.entity.CustomerAndCartEntity;
import com.microservices.shoppingservice.model.entity.CustomerAndOrderEntity;
import com.microservices.shoppingservice.repository.CheckoutStatusRepository;
import com.microservices.shoppingservice.repository.CustomerAndCartRepository;
import com.microservices.shoppingservice.repository.CustomerAndOrderRepository;

@Component
public class OnAnEvent {
	private static final Logger log = LoggerFactory.getLogger(OnAnEvent.class);
	
	@Autowired CustomerAndOrderRepository customerAndOrderRepo;
	@Autowired CustomerAndCartRepository customerAndCartRepo;
	@Autowired CheckoutStatusRepository checkoutStatusRepo;
	@Autowired CartServiceEndpoints cartAPI;
	
	//event triggered by payment service
	@KafkaListener(topics= "order-success", groupId="shopping-service-group")
	public void onSuccessFullPayment(OrderEntity order) {
		CustomerAndOrderEntity customerAndOrder = customerAndOrderRepo
				.findByCustomerIdAndOrderId(order.getCustomerId(), order.getOrderId())
				.orElseGet(CustomerAndOrderEntity::new);
		customerAndOrder.setCustomerId(order.getCustomerId());
		customerAndOrder.setOrderId(order.getOrderId());
		customerAndOrder.setStatus("SUCCESS");
		customerAndOrderRepo.save(customerAndOrder);

		CheckoutStatusEntity status = new CheckoutStatusEntity();
		status.setCustomerId(order.getCustomerId());
		status.setOrderId(order.getOrderId());
		status.setStatus("SUCCESS");
		status.setMessage("Payment completed and the order was confirmed.");
		status.setUpdatedAt(java.time.Instant.now());
		checkoutStatusRepo.save(status);
		customerAndCartRepo.findByCustomerId(order.getCustomerId()).ifPresent(mapping -> {
			cartAPI.deleteCartByCartId(mapping.getCartId());
		});
		log.info("Payment and order committed for customerId={} orderId={}", order.getCustomerId(), order.getOrderId());
	}
	
	@KafkaListener(topics= "reverse-shopping-data", groupId="shopping-service-reverse-group")
	public void onFailureTransactions (OrderEntity orderEntity) {
		CheckoutStatusEntity status = new CheckoutStatusEntity();
		status.setCustomerId(orderEntity.getCustomerId());
		status.setOrderId(orderEntity.getOrderId());
		status.setStatus("FAILED");
		status.setMessage("Payment or inventory validation failed. Your cart is still available.");
		status.setUpdatedAt(java.time.Instant.now());
		checkoutStatusRepo.save(status);
		log.warn("Order saga compensated for customerId={} orderId={}", orderEntity.getCustomerId(), orderEntity.getOrderId());
	}

	@KafkaListener(topics = "reverse-order", groupId = "shopping-service-order-reverse-group")
	@org.springframework.transaction.annotation.Transactional
	public void onInventoryReleased(OrderEntity order) {
		checkoutStatusRepo.findById(order.getCustomerId()).ifPresent(status -> {
			if (!"PROCESSING".equals(status.getStatus())
					|| !java.util.Objects.equals(status.getPaymentAttemptId(), order.getPaymentAttemptId())) return;
			status.setOrderId(order.getOrderId());
			status.setStatus("FAILED");
			status.setMessage("Payment failed or was cancelled. Inventory was released and the order was cancelled.");
			status.setUpdatedAt(java.time.Instant.now());
			checkoutStatusRepo.save(status);
			log.warn("Checkout cancellation confirmed after inventory release customerId={} orderId={}", order.getCustomerId(), order.getOrderId());
		});
	}
}
