package com.microservices.shoppingservice.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.Comparator;
import java.util.Locale;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import com.microservices.shoppingservice.externalAPI.cartAPI.CartEntity;
import com.microservices.shoppingservice.externalAPI.cartAPI.CartServiceEndpoints;
import com.microservices.shoppingservice.externalAPI.customerAPI.CustomerEntity;
import com.microservices.shoppingservice.externalAPI.customerAPI.CustomerServiceEndpoints;
import com.microservices.shoppingservice.externalAPI.inventoryAPI.InventoryEntity;
import com.microservices.shoppingservice.externalAPI.inventoryAPI.InventoryServiceEndpoints;
import com.microservices.shoppingservice.externalAPI.inventoryAPI.UpdatedInventoryQuantity;
import com.microservices.shoppingservice.externalAPI.orderAPI.OrderEntity;
import com.microservices.shoppingservice.externalAPI.orderAPI.OrderServiceEndpoints;
import com.microservices.shoppingservice.externalAPI.productAPI.ProductEntity;
import com.microservices.shoppingservice.externalAPI.productAPI.ProductServiceEndpoints;
import com.microservices.shoppingservice.kafka.OrderEvent;
import com.microservices.shoppingservice.kafka.PaymentCancellationEvent;
import com.microservices.shoppingservice.model.POJO.CustomerAndAllOrderDetails;
import com.microservices.shoppingservice.model.POJO.ProductAndInventory;
import com.microservices.shoppingservice.model.POJO.CatalogProduct;
import com.microservices.shoppingservice.model.POJO.ProductCatalogPage;
import com.microservices.shoppingservice.model.POJO.ProductCreationResult;
import com.microservices.shoppingservice.model.POJO.UpdateProductAndInventory;
import com.microservices.shoppingservice.model.entity.CustomerAndCartEntity;
import com.microservices.shoppingservice.model.entity.CustomerAndOrderEntity;
import com.microservices.shoppingservice.model.entity.CheckoutStatusEntity;
import com.microservices.shoppingservice.repository.CustomerAndCartRepository;
import com.microservices.shoppingservice.repository.CustomerAndOrderRepository;
import com.microservices.shoppingservice.repository.CheckoutStatusRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class ShoppingService {
	private static final Logger log = LoggerFactory.getLogger(ShoppingService.class);
	@Autowired CustomerAndCartRepository customerAndCartRepo;
	@Autowired CustomerAndOrderRepository customerAndOrderRepo;
	@Autowired CheckoutStatusRepository checkoutStatusRepo;
	
	@Autowired ProductServiceEndpoints productAPI;
	@Autowired InventoryServiceEndpoints inventoryAPI;
	@Autowired CustomerServiceEndpoints customerAPI;
	@Autowired CartServiceEndpoints cartAPI;
	@Autowired OrderServiceEndpoints orderAPI;
	
	@Autowired
	KafkaTemplate<String, OrderEvent> kafkaOrder;
	@Autowired KafkaTemplate<String, PaymentCancellationEvent> kafkaPaymentCancellation;
	@Value("${shopping.checkout.processing-timeout-seconds:300}")
	private long checkoutProcessingTimeoutSeconds;

	public ProductCatalogPage searchProducts(String query, int page, int requestedSize) {
		if (page < 0) throw new IllegalArgumentException("Page index must be zero or greater");
		int size = Math.max(1, Math.min(requestedSize, 20));
		String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		List<ProductEntity> products = productAPI.fetchAllProducts().getBody();
		if (products == null) products = List.of();

		List<CatalogProduct> matched = products.stream()
				.filter(product -> term.isEmpty()
						|| (term.matches("\\d+") && String.valueOf(product.getProductId()).equals(term))
						|| contains(product.getProductName(), term)
						|| contains(product.getProductDescription(), term))
				.sorted(Comparator.comparingInt(ProductEntity::getProductId))
				.map(product -> {
					int stock = 0;
					try {
						InventoryEntity inventory = inventoryAPI.fetchInventoryByProductId(product.getProductId()).getBody();
						if (inventory != null) stock = inventory.getQuantity();
					} catch (RuntimeException ignored) {
						// Missing inventory is presented as unavailable stock.
						log.warn("Catalogue product has no readable inventory record productId={}", product.getProductId());
					}
					return new CatalogProduct(product.getProductId(), product.getProductName(),
							product.getProductDescription(), product.getProductPrice(), stock);
				}).collect(Collectors.toList());

		long from = (long) page * size;
		List<CatalogProduct> content = from >= matched.size() ? List.of()
				: matched.subList((int) from, (int) Math.min(from + size, matched.size()));
		int pages = (int) Math.ceil((double) matched.size() / size);
		return new ProductCatalogPage(content, page, size, matched.size(), pages);
	}

	private boolean contains(String value, String term) {
		return value != null && value.toLowerCase(Locale.ROOT).contains(term);
	}
	
	public ProductCreationResult addProductAndInventory(ProductAndInventory productAndInventory) {
		ProductEntity product = new ProductEntity();
		product.setProductName(productAndInventory.getProductName());
		product.setProductDescription(productAndInventory.getProductDescription());
		product.setProductPrice(productAndInventory.getProductPrice());
		Integer productId = productAPI.addProduct(product).getBody();
		if (productId == null) throw new IllegalStateException("Product service did not return a product ID");
		
		InventoryEntity inventory = new InventoryEntity();
		inventory.setProductId(productId);
		inventory.setQuantity(productAndInventory.getQuantity());
		Integer inventoryId = inventoryAPI.addInventory(inventory).getBody();
		if (inventoryId == null) throw new IllegalStateException("Inventory service did not return an inventory ID");
		log.info("Created product and inventory productId={} inventoryId={} quantity={} name={}",
				productId, inventoryId, inventory.getQuantity(), product.getProductName());
		return new ProductCreationResult(productId, inventoryId, inventory.getQuantity(),
				product.getProductName(), product.getProductPrice());
	}

	public String updateProductAndInventory(int productId, UpdateProductAndInventory update) {
		if (update == null || (update.getProductName() == null && update.getProductDescription() == null
				&& update.getProductPrice() == null && update.getQuantity() == null)) {
			throw new IllegalArgumentException("Provide at least one product or inventory field to update");
		}
		if (update.getProductPrice() != null && update.getProductPrice() < 0) {
			throw new IllegalArgumentException("Product price must be zero or greater");
		}
		if (update.getQuantity() != null && update.getQuantity() < 0) {
			throw new IllegalArgumentException("Inventory quantity must be zero or greater");
		}
		ProductEntity product = productAPI.fetchProductById(productId).getBody();
		if (product == null) throw new IllegalArgumentException("Invalid product ID: " + productId);
		List<String> changed = new ArrayList<>();
		if (update.getProductName() != null || update.getProductDescription() != null || update.getProductPrice() != null) {
			var productUpdate = new com.microservices.shoppingservice.externalAPI.productAPI.UpdatedProduct();
			productUpdate.setProductName(update.getProductName());
			productUpdate.setProductDescription(update.getProductDescription());
			productUpdate.setProductPrice(update.getProductPrice());
			productAPI.updateProduct(productId, productUpdate);
			if (update.getProductName() != null) changed.add("name");
			if (update.getProductDescription() != null) changed.add("description");
			if (update.getProductPrice() != null) changed.add("price");
		}
		if (update.getQuantity() != null) {
			InventoryEntity inventory = inventoryAPI.fetchInventoryByProductId(productId).getBody();
			if (inventory == null) throw new IllegalArgumentException("Inventory not found for product ID: " + productId);
			var quantityUpdate = new UpdatedInventoryQuantity();
			quantityUpdate.setQuantity(update.getQuantity());
			inventoryAPI.updateInventoryByProductId(productId, quantityUpdate);
			changed.add("quantity");
		}
		log.info("Updated product productId={} fields={}", productId, changed);
		return "Updated product ID " + productId + ": " + String.join(", ", changed) + ".";
	}

	public int createCustomerWithEmptyCart(CustomerEntity customer) {
		CustomerEntity existingCustomer = customerAPI.searchCustomerByEmail(customer.getCustomerEmail()).getBody();
		int customerId = existingCustomer == null
				? customerAPI.addCustomer(customer).getBody() : existingCustomer.getCustomerId();
		if (customerAndCartRepo.findByCustomerId(customerId).isPresent()) return customerId;
		Integer createdCartId = cartAPI.addCart(new CartEntity()).getBody();
		if (createdCartId == null) throw new IllegalStateException("Cart service did not return a cart ID");
		int cartId = createdCartId;
		
		CustomerAndCartEntity customerAndCart = new CustomerAndCartEntity();
		customerAndCart.setCustomerId(customerId);
		customerAndCart.setCartId(cartId);
		customerAndCartRepo.save(customerAndCart);
		if (checkoutStatusRepo.findById(customerId).isEmpty()) {
			CheckoutStatusEntity initialStatus = new CheckoutStatusEntity();
			initialStatus.setCustomerId(customerId);
			initialStatus.setStatus("IDLE");
			initialStatus.setMessage("No checkout has been submitted.");
			initialStatus.setUpdatedAt(Instant.now());
			checkoutStatusRepo.save(initialStatus);
		}
		
		log.info("Created customer profile and cart for customerId={}", customerId);
		return customerId;
	}
	
	@org.springframework.transaction.annotation.Transactional
	public String addToCart(int customerId, 
			String authenticatedEmail, List<com.microservices.shoppingservice.externalAPI.cartAPI.LineItem> cartItems)
					throws Exception{
		assertCustomerAccess(customerId, authenticatedEmail);
		Optional<CustomerAndCartEntity> customerAndCart = customerAndCartRepo.findByCustomerId(customerId);
		customerAndCart.ifPresentOrElse(
				cusAndCart->{
					cartItems.forEach(item->{
						ProductEntity product = productAPI.fetchProductById(item.getProductId()).getBody();
						if (product == null) throw new IllegalArgumentException("Invalid productId: " + item.getProductId());
						item.setProductName(product.getProductName());
						item.setPrice(product.getProductPrice());
						item.setAvailableQuantity(inventoryAPI.fetchInventoryByProductId(item.getProductId()).getBody().getQuantity());
					});
					cartAPI.addNewLineItem(customerAndCart.get().getCartId(), cartItems);
					if (cartItems != null && !cartItems.isEmpty()) resetCheckoutAfterCartChange(customerId);
				}, 
				()->{
					throw new RuntimeException("CustomerAndCartEntity is returning null for the customerId");
				});
		return "Your item added to the cart successfully";
	}

	public CartEntity fetchCart(int customerId, String authenticatedEmail) throws Exception {
		assertCustomerAccess(customerId, authenticatedEmail);
		CustomerAndCartEntity mapping = customerAndCartRepo.findByCustomerId(customerId)
				.orElseThrow(() -> new IllegalArgumentException("Cart was not found for this customer"));
		CartEntity cart = cartAPI.fetchCartByCartId(mapping.getCartId()).getBody();
		if (cart != null && cart.getLineItems() != null) {
			cart.getLineItems().forEach(item -> item.setAvailableQuantity(
					inventoryAPI.fetchInventoryByProductId(item.getProductId()).getBody().getQuantity()));
		}
		return cart;
	}

	public CustomerEntity getCurrentCustomer(String authenticatedEmail) {
		CustomerEntity customer = customerAPI.searchCustomerByEmail(authenticatedEmail).getBody();
		if (customer == null || customerAndCartRepo.findByCustomerId(customer.getCustomerId()).isEmpty()) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.NOT_FOUND, "Customer profile is not set up for this account");
		}
		return customer;
	}

	public CartEntity fetchCurrentCart(String authenticatedEmail) throws Exception {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		return fetchCart(customer.getCustomerId(), authenticatedEmail);
	}

	@org.springframework.transaction.annotation.Transactional
	public String addToCurrentCart(String authenticatedEmail,
			List<com.microservices.shoppingservice.externalAPI.cartAPI.LineItem> cartItems) throws Exception {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		return addToCart(customer.getCustomerId(), authenticatedEmail, cartItems);
	}

	private void resetCheckoutAfterCartChange(int customerId) {
		CheckoutStatusEntity status = checkoutStatusRepo.findByCustomerIdForUpdate(customerId).orElse(null);
		if (status == null || (!"SUCCESS".equals(status.getStatus()) && !"FAILED".equals(status.getStatus()))) return;
		status.setOrderId(0);
		status.setPaymentAttemptId(null);
		status.setCancellationExpiresAt(null);
		status.setStatus("IDLE");
		status.setMessage("Cart updated. Ready for a new checkout.");
		status.setUpdatedAt(Instant.now());
		checkoutStatusRepo.save(status);
		log.info("Checkout reset after cart update customerId={}", customerId);
	}

	@org.springframework.transaction.annotation.Transactional
	public String placeCurrentOrder(String authenticatedEmail) throws Exception {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		return placeOrder(customer.getCustomerId(), authenticatedEmail, customer.getCustomerShippingAddress());
	}

	@org.springframework.transaction.annotation.Transactional
	public String placeCurrentOrder(String authenticatedEmail,
			com.microservices.shoppingservice.externalAPI.customerAPI.CustomerAddress shippingAddress) throws Exception {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		return placeOrder(customer.getCustomerId(), authenticatedEmail, shippingAddress);
	}

	@org.springframework.transaction.annotation.Transactional
	public CheckoutStatusEntity getCurrentCheckoutStatus(String authenticatedEmail) throws Exception {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		return getCheckoutStatus(customer.getCustomerId(), authenticatedEmail);
	}

	public CustomerAndAllOrderDetails getCurrentOrderHistory(String authenticatedEmail) throws Exception {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		return customerWithAllTheOrders(customer.getCustomerId());
	}

	public java.util.List<java.util.Map<String, Object>> getCurrentAddressHistory(String authenticatedEmail) {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		return customerAPI.addressHistory(customer.getCustomerId()).getBody();
	}

	public void updateCurrentShippingAddress(String authenticatedEmail,
			com.microservices.shoppingservice.externalAPI.customerAPI.CustomerAddress address) {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		if (address == null || address.getStreetName() == null || address.getStreetName().isBlank()
				|| address.getCity() == null || address.getCity().isBlank() || address.getPincode() <= 0) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.BAD_REQUEST, "A complete shipping address is required");
		}
		var update = new com.microservices.shoppingservice.externalAPI.customerAPI.CustomerAddressUpdate();
		update.setCustomerShippingAddress(address);
		customerAPI.updateCustomer(customer.getCustomerId(), update);
		log.info("Customer shipping address updated customerId={} city={}", customer.getCustomerId(), address.getCity());
	}
	
	@org.springframework.transaction.annotation.Transactional
	public String placeOrder(int customerId, String authenticatedEmail) throws Exception{
		CustomerEntity customer = customerAPI.searchCustomerByEmail(authenticatedEmail).getBody();
		return placeOrder(customerId, authenticatedEmail, customer == null ? null : customer.getCustomerShippingAddress());
	}

	@org.springframework.transaction.annotation.Transactional
	public String placeOrder(int customerId, String authenticatedEmail,
			com.microservices.shoppingservice.externalAPI.customerAPI.CustomerAddress shippingAddress) throws Exception{
		assertCustomerAccess(customerId, authenticatedEmail);
		CustomerEntity customerProfile = customerAPI.searchCustomerByEmail(authenticatedEmail).getBody();
		if (shippingAddress == null || shippingAddress.getStreetName() == null || shippingAddress.getStreetName().isBlank()
				|| shippingAddress.getCity() == null || shippingAddress.getCity().isBlank() || shippingAddress.getPincode() <= 0) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.BAD_REQUEST, "Select or add a shipping address before paying");
		}
		if (customerProfile == null || !sameAddress(customerProfile.getCustomerShippingAddress(), shippingAddress)) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.BAD_REQUEST, "Save and select a shipping address from your account before paying");
		}
		Optional<CustomerAndCartEntity> customerAndCart = customerAndCartRepo.findByCustomerId(customerId);
		if(customerAndCart.isPresent()) {
			int cartId = customerAndCart.get().getCartId();
			
			//get All lineItems from cart
			List<com.microservices.shoppingservice.externalAPI.cartAPI.LineItem> cartLineItems =
					cartAPI.fetchCartByCartId(cartId).getBody().getLineItems();
			
			if (cartLineItems == null || cartLineItems.isEmpty()) {
				throw new IllegalStateException("The cart is empty");
			}
		CheckoutStatusEntity checkout = getOrCreateCheckoutStatusForUpdate(customerId);
		expireStaleCheckout(checkout);
		if ("PROCESSING".equals(checkout.getStatus())) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.CONFLICT, "A checkout is already processing for this customer");
		}
			
			//Place Order
			
			List<com.microservices.shoppingservice.externalAPI.orderAPI.LineItem> orderLineItems = new ArrayList<>();
			//To fetch order items from cartLineItems
			cartLineItems.forEach(cartItem->{
				com.microservices.shoppingservice.externalAPI.orderAPI.LineItem order = 
						new com.microservices.shoppingservice.externalAPI.orderAPI.LineItem();
				order.setProductId(cartItem.getProductId());
				order.setProductName(cartItem.getProductName());
				order.setPrice(cartItem.getPrice());
				order.setQuantity(cartItem.getQuantity());
				
				orderLineItems.add(order);
			});
			
			OrderEntity orderEntity = new OrderEntity();
			orderEntity.setLineItems(orderLineItems);
//			/*int orderId = */orderAPI.addOrder(orderEntity)/*.getBody()*/; //ORDER PLACED//Kafka communication from order service
			
			//Kafka: code changed
			OrderEvent orderEvent = new OrderEvent();
			orderEvent.setOrderId(orderEntity.getOrderId());
			String paymentAttemptId = java.util.UUID.randomUUID().toString();
			Instant cancellationExpiresAt = Instant.now().plusSeconds(3);
			orderEvent.setPaymentAttemptId(paymentAttemptId);
			orderEvent.setPaymentConfirmationExpiresAtMillis(cancellationExpiresAt.toEpochMilli());
			List<com.microservices.shoppingservice.kafka.LineItem> lineItems = new ArrayList<>();
			orderEntity.getLineItems().forEach(item->{
				com.microservices.shoppingservice.kafka.LineItem itm = new com.microservices.shoppingservice.kafka.LineItem();
				itm.setItemId(item.getItemId());
				itm.setPrice(item.getPrice());
				itm.setProductId(item.getProductId());
				itm.setProductName(item.getProductName());
				itm.setQuantity(item.getQuantity());
				lineItems.add(itm);
			});
			orderEvent.setLineItems(lineItems);
			orderEvent.setCustomerId(customerId);
			var addressSnapshot = new com.microservices.shoppingservice.kafka.ShippingAddress();
			addressSnapshot.setDoorNo(shippingAddress.getDoorNo());
			addressSnapshot.setStreetName(shippingAddress.getStreetName());
			addressSnapshot.setLayout(shippingAddress.getLayout());
			addressSnapshot.setCity(shippingAddress.getCity());
			addressSnapshot.setPincode(shippingAddress.getPincode());
			orderEvent.setShippingAddress(addressSnapshot);
			checkout.setOrderId(0);
			checkout.setPaymentAttemptId(paymentAttemptId);
			checkout.setCancellationExpiresAt(cancellationExpiresAt);
			checkout.setStatus("PROCESSING");
			checkout.setMessage("Payment confirmation is pending. You can cancel within 3 seconds.");
			checkout.setUpdatedAt(Instant.now());
			checkoutStatusRepo.save(checkout);
			kafkaOrder.send("new-order", orderEvent); //inventory and payment saga starts after customer clicks Pay
			log.info("Checkout submitted for customerId={} with {} items", customerId, orderLineItems.size());
			
			//Inventory updation after successfully order placed
//			orderEntity.getLineItems().forEach(orderedItem->{
//				int oldQuantityOfTheItem = inventoryAPI.fetchInventoryByProductId(orderedItem.getProductId()).getBody().getQuantity();
//				int quantityOrdered = orderedItem.getQuantity();
//				int currentQuantityOfTheItem = oldQuantityOfTheItem - quantityOrdered;
//				UpdatedInventoryQuantity updatedInventoryQuantity = new UpdatedInventoryQuantity();
//				updatedInventoryQuantity.setQuantity(currentQuantityOfTheItem);
//				inventoryAPI.updateInventoryByProductId(orderedItem.getProductId(), updatedInventoryQuantity);
//			});
			
			//mapping customerId with successfully order's orderId
//			CustomerAndOrderEntity customerAndOrder = new CustomerAndOrderEntity();
//			customerAndOrder.setCustomerId(customerId);
//			customerAndOrder.setOrderId(orderId);
//			customerAndOrderRepo.save(customerAndOrder);
			
			return "Payment submitted. Order and inventory processing is in progress.";
		}
		else throw new Exception("Customer is not present in Customer_Cart database");
	}

	@org.springframework.transaction.annotation.Transactional
	public String cancelCurrentPayment(String authenticatedEmail) {
		CustomerEntity customer = getCurrentCustomer(authenticatedEmail);
		CheckoutStatusEntity checkout = getOrCreateCheckoutStatusForUpdate(customer.getCustomerId());
		Instant now = Instant.now();
		if (!"PROCESSING".equals(checkout.getStatus()) || checkout.getPaymentAttemptId() == null) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.CONFLICT, "There is no cancellable payment in progress");
		}
		if (checkout.getCancellationExpiresAt() == null || now.isAfter(checkout.getCancellationExpiresAt())) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.CONFLICT, "The 3-second cancellation window has ended");
		}
		kafkaPaymentCancellation.send("payment-cancel-requested", checkout.getPaymentAttemptId(),
				new PaymentCancellationEvent(checkout.getPaymentAttemptId(), checkout.getCancellationExpiresAt().plusMillis(1000).toEpochMilli()));
		checkout.setMessage("Cancellation requested. Releasing reserved inventory and cancelling the order.");
		checkout.setUpdatedAt(now);
		checkoutStatusRepo.save(checkout);
		log.info("Payment cancellation requested customerId={} paymentAttemptId={}", customer.getCustomerId(), checkout.getPaymentAttemptId());
		return "Cancellation requested. Inventory and order compensation is in progress.";
	}

	private boolean sameAddress(com.microservices.shoppingservice.externalAPI.customerAPI.CustomerAddress left,
			com.microservices.shoppingservice.externalAPI.customerAPI.CustomerAddress right) {
		return left != null && right != null && left.getDoorNo() == right.getDoorNo()
				&& left.getPincode() == right.getPincode()
				&& java.util.Objects.equals(left.getStreetName(), right.getStreetName())
				&& java.util.Objects.equals(left.getLayout(), right.getLayout())
				&& java.util.Objects.equals(left.getCity(), right.getCity());
	}

	@org.springframework.transaction.annotation.Transactional
	public CheckoutStatusEntity getCheckoutStatus(int customerId, String authenticatedEmail) throws Exception {
		assertCustomerAccess(customerId, authenticatedEmail);
		CheckoutStatusEntity status = getOrCreateCheckoutStatusForUpdate(customerId);
		expireStaleCheckout(status);
		return status;
	}

	private CheckoutStatusEntity getOrCreateCheckoutStatusForUpdate(int customerId) {
		CheckoutStatusEntity status = checkoutStatusRepo.findByCustomerIdForUpdate(customerId).orElse(null);
		if (status != null) return status;
		CheckoutStatusEntity initial = new CheckoutStatusEntity();
		initial.setCustomerId(customerId);
		initial.setStatus("IDLE");
		initial.setMessage("No checkout has been submitted.");
		initial.setUpdatedAt(Instant.now());
		checkoutStatusRepo.saveAndFlush(initial);
		return checkoutStatusRepo.findByCustomerIdForUpdate(customerId).orElseThrow();
	}

	private void expireStaleCheckout(CheckoutStatusEntity status) {
		Instant now = Instant.now();
		boolean missingTimestamp = status.getUpdatedAt() == null;
		boolean cancellationTimedOut = status.getMessage() != null
				&& status.getMessage().startsWith("Cancellation requested")
				&& status.getUpdatedAt() != null
				&& status.getUpdatedAt().plusSeconds(30).isBefore(now);
		boolean timedOut = !missingTimestamp && status.getUpdatedAt()
				.plusSeconds(checkoutProcessingTimeoutSeconds).isBefore(now);
		if ("PROCESSING".equals(status.getStatus()) && cancellationTimedOut) {
			status.setStatus("FAILED");
			status.setMessage("Cancellation confirmation timed out. The order can be retried; inventory validation still applies.");
			status.setUpdatedAt(now);
			checkoutStatusRepo.save(status);
			log.warn("Checkout cancellation timed out customerId={} orderId={}", status.getCustomerId(), status.getOrderId());
		} else if ("PROCESSING".equals(status.getStatus()) && (missingTimestamp || timedOut)) {
			Instant staleSince = status.getUpdatedAt();
			status.setStatus("FAILED");
			status.setMessage("The previous checkout timed out. Your cart is still available; confirm order history before retrying.");
			status.setUpdatedAt(now);
			checkoutStatusRepo.save(status);
			log.warn("Stale checkout released customerId={} staleSince={}", status.getCustomerId(),
					missingTimestamp ? "unknown" : staleSince);
		}
	}

	private void assertCustomerAccess(int customerId, String authenticatedEmail) {
		if (authenticatedEmail == null || authenticatedEmail.isBlank() || "anonymous".equals(authenticatedEmail)) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.FORBIDDEN, "Customer login is required");
		}
		CustomerEntity customer = customerAPI.searchCustomerByEmail(authenticatedEmail).getBody();
		if (customer == null || customer.getCustomerId() != customerId) {
			throw new org.springframework.web.server.ResponseStatusException(
					org.springframework.http.HttpStatus.FORBIDDEN, "This customer account cannot access the requested cart");
		}
	}
	
	public CustomerAndAllOrderDetails customerWithAllTheOrders(int customerId) throws Exception{
		List<CustomerAndOrderEntity> customerAndOrders = customerAndOrderRepo.findByCustomerId(customerId);
		
		//Debug:
		log.info("Loading order history for customerId={} orderCount={}", customerId,
				customerAndOrders == null ? 0 : customerAndOrders.size());
		
		if(customerAndOrders != null) {
			//fetch all the orderIdsList
			List<Integer> orderIdsList =
					customerAndOrders.stream()
					.map(customerAndOrder -> customerAndOrder.getOrderId()).collect(Collectors.toList());
			
			//Debug:
			
			//invoke customer service to get the customer details for the customerId passed in the request
			CustomerEntity customer = customerAPI.searchCustomer(customerId).getBody();
			
			//invoke Order service to get all the order for the customer
			List<OrderEntity> allOrdersOfTheCustomer = new ArrayList<>();
			orderIdsList.forEach(orderId->{
				allOrdersOfTheCustomer.add(orderAPI.searchOrderById(orderId).getBody());
			});
			
			//debug:
			log.debug("Loaded {} orders for customerId={}", allOrdersOfTheCustomer.size(), customerId);
			
			//aggregate both the response and prepare the final response for client
			CustomerAndAllOrderDetails allDetails = new CustomerAndAllOrderDetails();
			allDetails.setCustomerId(customerId);
			allDetails.setCustomerName(customer.getCustomerName());
			allDetails.setCustomerEmail(customer.getCustomerEmail());
			allDetails.setOrders(allOrdersOfTheCustomer);
			
			//return the aggregated response to client
			return allDetails;
		}
		else throw new Exception("Please provide valid customer_id");
	}
	
}
