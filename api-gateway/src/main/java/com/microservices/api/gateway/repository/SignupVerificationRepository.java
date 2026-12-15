package com.microservices.api.gateway.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.microservices.api.gateway.entity.SignupVerification;

public interface SignupVerificationRepository extends JpaRepository<SignupVerification, Long> {
    Optional<SignupVerification> findTopByEmailAndAccountTypeOrderByCreatedAtDesc(String email, String accountType);
    void deleteByEmailAndAccountType(String email, String accountType);
}
