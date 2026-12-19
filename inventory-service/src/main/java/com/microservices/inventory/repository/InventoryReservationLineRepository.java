package com.microservices.inventory.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.microservices.inventory.model.InventoryReservationLine;

public interface InventoryReservationLineRepository extends JpaRepository<InventoryReservationLine, Long> {
    List<InventoryReservationLine> findByPaymentAttemptIdOrderByProductId(String paymentAttemptId);
}
