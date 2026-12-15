package com.microservices.api.gateway.external;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "CUSTOMER-SERVICE")
public interface CustomerProfileClient {
    @PutMapping("/api/customer/email")
    ResponseEntity<Void> updateEmail(@RequestBody CustomerEmailUpdate update);
}
