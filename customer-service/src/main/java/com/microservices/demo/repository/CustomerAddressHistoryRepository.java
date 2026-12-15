package com.microservices.demo.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.microservices.demo.model.CustomerAddressHistory;

public interface CustomerAddressHistoryRepository extends JpaRepository<CustomerAddressHistory, Long> {
    List<CustomerAddressHistory> findByCustomerIdOrderByArchivedAtDesc(int customerId);
}
