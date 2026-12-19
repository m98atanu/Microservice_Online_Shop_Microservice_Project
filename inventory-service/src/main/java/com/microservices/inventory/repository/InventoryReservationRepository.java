package com.microservices.inventory.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.microservices.inventory.model.InventoryReservation;
import jakarta.persistence.LockModeType;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from InventoryReservation r where r.paymentAttemptId = :paymentAttemptId")
    Optional<InventoryReservation> findByPaymentAttemptIdForUpdate(@Param("paymentAttemptId") String paymentAttemptId);
}
