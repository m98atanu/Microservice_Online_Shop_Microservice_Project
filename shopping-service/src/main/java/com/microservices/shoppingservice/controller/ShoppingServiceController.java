package com.microservices.shoppingservice.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.microservices.shoppingservice.externalAPI.customerAPI.CustomerEntity;
import com.microservices.shoppingservice.model.POJO.CustomerAndAllOrderDetails;
import com.microservices.shoppingservice.model.POJO.ProductAndInventory;
import com.microservices.shoppingservice.model.POJO.ProductCatalogPage;
import com.microservices.shoppingservice.model.POJO.ProductCreationResult;
import com.microservices.shoppingservice.model.POJO.CheckoutSubmission;
import com.microservices.shoppingservice.model.POJO.UpdateProductAndInventory;
import com.microservices.shoppingservice.externalAPI.cartAPI.CartEntity;
import com.microservices.shoppingservice.model.entity.CheckoutStatusEntity;
import com.microservices.shoppingservice.service.ShoppingService;

@RestController
@RequestMapping("/api/shoppingservice")
public class ShoppingServiceController {
	@Autowired ShoppingService shoppingService;

	@GetMapping("/products")
	public ResponseEntity<ProductCatalogPage> searchProducts(
			@RequestParam(defaultValue = "") String q,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return ResponseEntity.ok(shoppingService.searchProducts(q, page, size));
	}
	
	@PostMapping("/products")
	public ResponseEntity<ProductCreationResult> addProductAndInventory(@RequestBody ProductAndInventory productAndInventory) {
		return new ResponseEntity<>(shoppingService.addProductAndInventory(productAndInventory), HttpStatus.CREATED);
	}

	@PutMapping("/products/{productId}")
	public ResponseEntity<String> updateProductAndInventory(@PathVariable int productId,
			@RequestBody UpdateProductAndInventory update) {
		return ResponseEntity.ok(shoppingService.updateProductAndInventory(productId, update));
	}
	
	@PostMapping("/customer")
	public ResponseEntity<Integer> createCustomerWithEmptyCart(@RequestBody CustomerEntity customer) {
		return new ResponseEntity<>(shoppingService.createCustomerWithEmptyCart(customer), HttpStatus.CREATED);
	}

	@GetMapping("/customer/me")
	public ResponseEntity<CustomerEntity> currentCustomer(@RequestHeader("X-Authenticated-Email") String email) {
		return ResponseEntity.ok(shoppingService.getCurrentCustomer(email));
	}

	@GetMapping("/customer/me/cart")
	public ResponseEntity<CartEntity> currentCart(@RequestHeader("X-Authenticated-Email") String email) throws Exception {
		return ResponseEntity.ok(shoppingService.fetchCurrentCart(email));
	}

	@PutMapping("/customer/me/cart")
	public ResponseEntity<String> updateCurrentCart(@RequestHeader("X-Authenticated-Email") String email,
			@RequestBody List<com.microservices.shoppingservice.externalAPI.cartAPI.LineItem> cartItems) throws Exception {
		return ResponseEntity.accepted().body(shoppingService.addToCurrentCart(email, cartItems));
	}

	@PostMapping("/customer/me/order")
	public ResponseEntity<CheckoutSubmission> placeCurrentOrder(@RequestHeader("X-Authenticated-Email") String email,
			@RequestBody com.microservices.shoppingservice.externalAPI.customerAPI.CustomerAddress shippingAddress) throws Exception {
		String message = shoppingService.placeCurrentOrder(email, shippingAddress);
		CheckoutStatusEntity status = shoppingService.getCurrentCheckoutStatus(email);
		return ResponseEntity.accepted().body(new CheckoutSubmission(message,
				status.getCancellationExpiresAt() == null ? 0 : status.getCancellationExpiresAt().toEpochMilli()));
	}

	@PostMapping("/customer/me/order/cancel")
	public ResponseEntity<String> cancelCurrentPayment(@RequestHeader("X-Authenticated-Email") String email) {
		return ResponseEntity.accepted().body(shoppingService.cancelCurrentPayment(email));
	}

	@GetMapping("/customer/me/checkout-status")
	public ResponseEntity<CheckoutStatusEntity> currentCheckoutStatus(
			@RequestHeader("X-Authenticated-Email") String email) throws Exception {
		return ResponseEntity.ok(shoppingService.getCurrentCheckoutStatus(email));
	}

	@GetMapping("/customer/me/orders")
	public ResponseEntity<CustomerAndAllOrderDetails> currentOrderHistory(
			@RequestHeader("X-Authenticated-Email") String email) throws Exception {
		return ResponseEntity.ok(shoppingService.getCurrentOrderHistory(email));
	}

	@GetMapping("/customer/me/addresses/history")
	public ResponseEntity<?> currentAddressHistory(@RequestHeader("X-Authenticated-Email") String email) {
		return ResponseEntity.ok(shoppingService.getCurrentAddressHistory(email));
	}

	@PutMapping("/customer/me/shipping-address")
	public ResponseEntity<Void> updateCurrentShippingAddress(@RequestHeader("X-Authenticated-Email") String email,
			@RequestBody com.microservices.shoppingservice.externalAPI.customerAPI.CustomerAddress address) {
		shoppingService.updateCurrentShippingAddress(email, address);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/customer/{customerId}/cart")
	public ResponseEntity<CartEntity> fetchCart(@PathVariable int customerId,
			@RequestHeader("X-Authenticated-Email") String email) throws Exception {
		return ResponseEntity.ok(shoppingService.fetchCart(customerId, email));
	}
	
	@PutMapping("/customer/{customerId}/cart")
	public ResponseEntity<String> addToCart(@PathVariable int customerId, 
			@RequestHeader("X-Authenticated-Email") String email,
			@RequestBody List<com.microservices.shoppingservice.externalAPI.cartAPI.LineItem> cartItems) 
					throws Exception{
		return new ResponseEntity<>(shoppingService.addToCart(customerId, email, cartItems), HttpStatus.ACCEPTED);
	}
	
	@PostMapping("/customer/{customerId}/order")
	public ResponseEntity<String> placeOrder(@PathVariable int customerId,
			@RequestHeader("X-Authenticated-Email") String email) throws Exception{
		return new ResponseEntity<>(shoppingService.placeOrder(customerId, email), HttpStatus.ACCEPTED);
	}

	@GetMapping("/customer/{customerId}/checkout-status")
	public ResponseEntity<CheckoutStatusEntity> getCheckoutStatus(@PathVariable int customerId,
			@RequestHeader("X-Authenticated-Email") String email) throws Exception {
		return ResponseEntity.ok(shoppingService.getCheckoutStatus(customerId, email));
	}
	
	@GetMapping("/customer/{customerId}/orders")
	public ResponseEntity<CustomerAndAllOrderDetails> customerWithAllTheOrders(@PathVariable int customerId) throws Exception{
		return new ResponseEntity<CustomerAndAllOrderDetails>(shoppingService.customerWithAllTheOrders(customerId), HttpStatus.OK);
	}
	
	//FALLBACK HAS NOT APPLIED YET. ALSO NECESSARY THINGS NEED TO WRITE IN application.properties FILE FOR THIS, WHICH IS YET TO COMPLETE
}
