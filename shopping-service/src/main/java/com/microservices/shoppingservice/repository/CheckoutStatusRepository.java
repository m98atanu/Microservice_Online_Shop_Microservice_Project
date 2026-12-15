package com.microservices.shoppingservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.microservices.shoppingservice.model.entity.CheckoutStatusEntity;

@Repository
public interface CheckoutStatusRepository extends JpaRepository<CheckoutStatusEntity, Integer> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select status from CheckoutStatusEntity status where status.customerId = :customerId")
    java.util.Optional<CheckoutStatusEntity> findByCustomerIdForUpdate(@org.springframework.data.repository.query.Param("customerId") int customerId);
}
