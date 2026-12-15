package com.microservices.api.gateway.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.microservices.api.gateway.entity.EmailChangeVerification;

@Repository
public interface EmailChangeVerificationRepository extends JpaRepository<EmailChangeVerification, Long> {
    List<EmailChangeVerification> findByCurrentEmailAndCompletedFalse(String currentEmail);
    Optional<EmailChangeVerification> findTopByCurrentEmailAndCompletedFalseOrderByCreatedAtDesc(String currentEmail);
}
