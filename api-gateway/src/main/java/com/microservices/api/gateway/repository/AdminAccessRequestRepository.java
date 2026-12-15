package com.microservices.api.gateway.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.microservices.api.gateway.entity.AdminAccessRequest;

@Repository
public interface AdminAccessRequestRepository extends JpaRepository<AdminAccessRequest, Long> {
    List<AdminAccessRequest> findByRequesterEmailAndStatus(String requesterEmail, String status);
    Optional<AdminAccessRequest> findByDecisionTokenHashAndStatus(String decisionTokenHash, String status);
}
