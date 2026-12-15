package com.microservices.api.gateway.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.microservices.api.gateway.model.EmailChangeConfirmPayload;
import com.microservices.api.gateway.model.EmailChangeRequestPayload;
import com.microservices.api.gateway.service.EmailChangeService;

@RestController
@RequestMapping("/profile")
public class ProfileController {
    private final EmailChangeService service;
    public ProfileController(EmailChangeService service) { this.service = service; }
    @GetMapping("/me") public ResponseEntity<?> me(Authentication auth) {
        return ResponseEntity.ok(java.util.Map.of("email", service.current(auth)));
    }
    @PostMapping("/email-change/request") public ResponseEntity<String> request(Authentication auth, @RequestBody EmailChangeRequestPayload payload) {
        return ResponseEntity.ok(service.request(auth, payload.getNewEmail()));
    }
    @PostMapping("/email-change/confirm") public ResponseEntity<String> confirm(Authentication auth, @RequestBody EmailChangeConfirmPayload payload) {
        return ResponseEntity.ok(service.confirm(auth, payload.getCurrentEmailCode(), payload.getNewEmailCode()));
    }
}
