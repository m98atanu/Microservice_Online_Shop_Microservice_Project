package com.microservices.inventory.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import com.microservices.inventory.model.InventoryEntity;

@Repository
public interface InventoryRepository extends JpaRepository<InventoryEntity, Integer> {
	Optional<InventoryEntity> findByProductId(int productId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select inventory from InventoryEntity inventory where inventory.productId = :productId")
	Optional<InventoryEntity> findByProductIdForUpdate(@Param("productId") int productId);
}
