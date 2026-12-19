package com.microservices.inventory.service;

import java.util.Optional;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.microservices.inventory.DTO.UpdatedInventoryQuantity;
import com.microservices.inventory.exceptionhandler.InvalidInventoryIdException;
import com.microservices.inventory.exceptionhandler.InvalidProductIdException;
import com.microservices.inventory.external.APIEndpoints.ProductEntity;
import com.microservices.inventory.external.APIEndpoints.ProductServiceEndpoints;
import com.microservices.inventory.model.InventoryEntity;
import com.microservices.inventory.model.InventoryReservation;
import com.microservices.inventory.model.InventoryReservationLine;
import com.microservices.inventory.repository.InventoryRepository;
import com.microservices.inventory.repository.InventoryReservationRepository;
import com.microservices.inventory.repository.InventoryReservationLineRepository;

@Service
public class InventoryService {
	private static final Logger log = LoggerFactory.getLogger(InventoryService.class);
	@Autowired
	InventoryRepository inventoryRepo;
	@Autowired InventoryReservationRepository reservationRepo;
	@Autowired InventoryReservationLineRepository reservationLineRepo;
	
	@Autowired
	ProductServiceEndpoints productServiceEndpoints;

	@Transactional(rollbackFor = Exception.class)
	public ReservationResult reserveOrderInventory(int orderId, List<com.microservices.order.model.LineItem> items) {
		return reserveOrderInventory(orderId, "legacy-order-" + orderId, items);
	}

	@Transactional(rollbackFor = Exception.class)
	public ReservationResult reserveOrderInventory(int orderId, String paymentAttemptId,
			List<com.microservices.order.model.LineItem> items) {
		if (orderId <= 0) throw new IllegalArgumentException("A persisted order ID is required for inventory reservation");
		if (paymentAttemptId == null || paymentAttemptId.isBlank()) throw new IllegalArgumentException("A payment attempt ID is required for inventory reservation");
		Map<Integer, Integer> requiredByProduct = aggregateAndValidate(items);
		var previous = reservationRepo.findByPaymentAttemptIdForUpdate(paymentAttemptId).orElse(null);
		if (previous != null) {
			return switch (previous.getStatus()) {
				case "RESERVED" -> ReservationResult.ALREADY_RESERVED;
				case "REJECTED" -> ReservationResult.ALREADY_REJECTED;
				case "RELEASED" -> ReservationResult.ALREADY_RELEASED;
				case "COMMITTED" -> ReservationResult.ALREADY_COMMITTED;
				default -> ReservationResult.ALREADY_FINALIZED;
			};
		}
		InventoryReservation reservation = new InventoryReservation();
		reservation.setOrderId(orderId);
		reservation.setPaymentAttemptId(paymentAttemptId);
		reservation.setStatus("PROCESSING");
		reservation.setUpdatedAt(java.time.Instant.now());
		reservationRepo.saveAndFlush(reservation);
		Map<Integer, InventoryEntity> lockedInventory = new TreeMap<>();
		for (Map.Entry<Integer, Integer> entry : requiredByProduct.entrySet()) {
			InventoryEntity inventory = inventoryRepo.findByProductIdForUpdate(entry.getKey()).orElse(null);
			if (inventory == null || inventory.getQuantity() < entry.getValue()) {
				log.warn("Inventory reservation rejected for productId={} required={}", entry.getKey(), entry.getValue());
				reservation.setStatus("REJECTED");
				reservation.setUpdatedAt(java.time.Instant.now());
				reservationRepo.save(reservation);
				return ReservationResult.REJECTED;
			}
			lockedInventory.put(entry.getKey(), inventory);
		}
		lockedInventory.forEach((productId, inventory) -> {
			inventory.setQuantity(inventory.getQuantity() - requiredByProduct.get(productId));
			inventoryRepo.save(inventory);
			InventoryReservationLine line = new InventoryReservationLine();
			line.setOrderId(orderId);
			line.setPaymentAttemptId(paymentAttemptId);
			line.setProductId(productId);
			line.setQuantity(requiredByProduct.get(productId));
			reservationLineRepo.save(line);
		});
		reservation.setStatus("RESERVED");
		reservation.setUpdatedAt(java.time.Instant.now());
		reservationRepo.save(reservation);
		log.info("Inventory reserved for {} distinct products", lockedInventory.size());
		return ReservationResult.RESERVED;
	}

	@Transactional(rollbackFor = Exception.class)
	public ReservationResult releaseOrderInventory(int orderId) {
		return releaseOrderInventory(orderId, "legacy-order-" + orderId);
	}

	@Transactional(rollbackFor = Exception.class)
	public ReservationResult releaseOrderInventory(int orderId, String paymentAttemptId) {
		InventoryReservation reservation = reservationRepo.findByPaymentAttemptIdForUpdate(paymentAttemptId).orElse(null);
		if (reservation == null) throw new IllegalStateException("Inventory reservation was not found for orderId=" + orderId);
		if ("RELEASED".equals(reservation.getStatus())) return ReservationResult.ALREADY_RELEASED;
		if (!"RESERVED".equals(reservation.getStatus())) return ReservationResult.ALREADY_FINALIZED;
		List<InventoryReservationLine> lines = reservationLineRepo.findByPaymentAttemptIdOrderByProductId(paymentAttemptId);
		for (InventoryReservationLine line : lines) {
			int productId = line.getProductId();
			InventoryEntity inventory = inventoryRepo.findByProductIdForUpdate(productId)
					.orElseThrow(() -> new IllegalStateException("Inventory is missing for productId=" + productId));
			inventory.setQuantity(Math.addExact(inventory.getQuantity(), line.getQuantity()));
			inventoryRepo.save(inventory);
		}
		reservation.setStatus("RELEASED");
		reservation.setUpdatedAt(java.time.Instant.now());
		reservationRepo.save(reservation);
		log.info("Inventory released orderId={} productCount={}", orderId, lines.size());
		return ReservationResult.RELEASED;
	}

	@Transactional(rollbackFor = Exception.class)
	public ReservationResult commitOrderInventory(int orderId) {
		return commitOrderInventory(orderId, "legacy-order-" + orderId);
	}

	@Transactional(rollbackFor = Exception.class)
	public ReservationResult commitOrderInventory(int orderId, String paymentAttemptId) {
		InventoryReservation reservation = reservationRepo.findByPaymentAttemptIdForUpdate(paymentAttemptId).orElse(null);
		if (reservation == null) throw new IllegalStateException("Inventory reservation was not found for orderId=" + orderId);
		if ("COMMITTED".equals(reservation.getStatus())) return ReservationResult.ALREADY_COMMITTED;
		if (!"RESERVED".equals(reservation.getStatus())) return ReservationResult.ALREADY_FINALIZED;
		reservation.setStatus("COMMITTED");
		reservation.setUpdatedAt(java.time.Instant.now());
		reservationRepo.save(reservation);
		log.info("Inventory reservation committed orderId={}", orderId);
		return ReservationResult.COMMITTED;
	}

	private Map<Integer, Integer> aggregateAndValidate(List<com.microservices.order.model.LineItem> items) {
		if (items == null || items.isEmpty()) throw new IllegalArgumentException("Order must contain at least one item");
		Map<Integer, Integer> requiredByProduct = new TreeMap<>();
		for (var item : items) {
			if (item == null || item.getProductId() <= 0 || item.getQuantity() <= 0)
				throw new IllegalArgumentException("Order product IDs and quantities must be positive");
			requiredByProduct.merge(item.getProductId(), item.getQuantity(), Math::addExact);
		}
		return requiredByProduct;
	}

	public enum ReservationResult { RESERVED, REJECTED, ALREADY_RESERVED, ALREADY_REJECTED, COMMITTED, ALREADY_COMMITTED, RELEASED, ALREADY_RELEASED, ALREADY_FINALIZED }
	
	public int addInventory(InventoryEntity inventory) throws InvalidProductIdException{
		if (inventory.getQuantity() < 0) throw new IllegalArgumentException("Inventory quantity cannot be negative");
		Optional<ProductEntity> productInDbWithSameProductId = 
				Optional.of(productServiceEndpoints.fetchProductById(inventory.getProductId()).getBody());
		Optional<InventoryEntity> InventoryInDbWithSameProductName =
				inventoryRepo.findByProductId(inventory.getProductId());
		if(productInDbWithSameProductId.isPresent() && InventoryInDbWithSameProductName.isEmpty()) {
			return inventoryRepo.save(inventory).getInventoryId();
		}
		else throw new InvalidProductIdException("Invalid ProductId");
	}
	
	public InventoryEntity fetchInventoryById(int inventoryId) throws InvalidInventoryIdException{
		Optional<InventoryEntity> inventoryInDb = inventoryRepo.findById(inventoryId);
		if(inventoryInDb.isPresent()) {
			return inventoryInDb.get();
		}
		else throw new InvalidInventoryIdException("Invalid inventoryId");
	}
	
	public InventoryEntity fetchInventoryByProductId(int productId) throws InvalidProductIdException{
		Optional<InventoryEntity> inventoryInDbWithSameProductId = inventoryRepo.findByProductId(productId);
		if(inventoryInDbWithSameProductId.isPresent()) {
			return inventoryInDbWithSameProductId.get();
		}
		else throw new InvalidProductIdException("Invalid productId");
	}
	
	@Transactional
	public String updateInventory(int productId, UpdatedInventoryQuantity updatedQuantity) throws InvalidProductIdException{
		int quantity = updatedQuantity.getQuantity().orElseThrow();
		if (quantity < 0) throw new org.springframework.web.server.ResponseStatusException(
				org.springframework.http.HttpStatus.BAD_REQUEST, "Inventory quantity cannot be negative");
		InventoryEntity inventory = inventoryRepo.findByProductIdForUpdate(productId)
				.orElseThrow(() -> new InvalidProductIdException("Invalid productId"));
		inventory.setQuantity(quantity);
		inventoryRepo.save(inventory);
		return "Inventory updated successfully :)";
	}
	
	public String deleteInventoryById(int inventoryId) throws InvalidInventoryIdException{
		inventoryRepo.findById(inventoryId).ifPresentOrElse(
				inventory-> inventoryRepo.deleteById(inventoryId),
				()-> {
					throw new RuntimeException(new InvalidInventoryIdException("Invalid inventoryId"));
				});
		return "inventory deleted successfully :( ";
	}
}

























