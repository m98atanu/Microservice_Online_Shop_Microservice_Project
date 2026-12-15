package com.microservices.api.gateway.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.util.UriComponentsBuilder;

import com.microservices.api.gateway.entity.Admin;
import com.microservices.api.gateway.entity.AdminAccessRequest;
import com.microservices.api.gateway.model.AdminAccessRequestPayload;
import com.microservices.api.gateway.repository.AdminAccessRequestRepository;
import com.microservices.api.gateway.repository.AdminRepository;

@Service
public class AdminAccessRequestService {
    private static final Logger log = LoggerFactory.getLogger(AdminAccessRequestService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AdminRepository adminRepository;
    private final AdminAccessRequestRepository requestRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;

    @Value("${app.admin-approval.recipient}")
    private String approverEmail;

    @Value("${app.admin-approval.base-url}")
    private String approvalBaseUrl;

    @Value("${app.admin-approval.token-valid-hours:48}")
    private long tokenValidHours;

    public AdminAccessRequestService(AdminRepository adminRepository,
            AdminAccessRequestRepository requestRepository, PasswordEncoder passwordEncoder,
            MailService mailService) {
        this.adminRepository = adminRepository;
        this.requestRepository = requestRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
    }

    public String requestAccess(AdminAccessRequestPayload payload) {
        String email = normalizeEmail(payload.getEmail());
        if (payload.getPassword() == null || payload.getPassword().length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least 8 characters");
        }
        return createRequest(email, payload.getReason(), passwordEncoder.encode(payload.getPassword()));
    }

    public String requestAccessVerified(String email, String reason, String encodedPassword) {
        String normalized = normalizeEmail(email);
        return createRequest(normalized, reason, encodedPassword);
    }

    private String createRequest(String email, String rawReason, String encodedPassword) {
        String reason = rawReason == null ? "" : rawReason.trim();
        if (reason.length() < 10 || reason.length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Explain why admin access is needed (10 to 2000 characters)");
        }
        if (adminRepository.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists for this email address");
        }
        if (!requestRepository.findByRequesterEmailAndStatus(email, "PENDING").isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An admin access request is already pending for this email");
        }

        String rawToken = randomToken();
        AdminAccessRequest request = new AdminAccessRequest();
        request.setRequesterEmail(email);
        request.setReason(reason);
        request.setPasswordHash(encodedPassword);
        request.setDecisionTokenHash(sha256(rawToken));
        request.setStatus("PENDING");
        request.setCreatedAt(Instant.now());
        request.setExpiresAt(Instant.now().plus(tokenValidHours, ChronoUnit.HOURS));
        request = requestRepository.save(request);

        String reviewLink = UriComponentsBuilder.fromUriString(approvalBaseUrl)
                .queryParam("adminApproval", "true")
                .queryParam("token", rawToken)
                .build().toUriString();
        String body = "Admin access request\n\nRequester: " + email + "\n\nReason:\n" + reason
                + "\n\nReview and approve or reject this request here:\n" + reviewLink
                + "\n\nThis link expires in " + tokenValidHours + " hours and can be used once.";
        try {
            mailService.send(approverEmail, "Admin access request: " + email, body);
        } catch (RuntimeException exception) {
            requestRepository.delete(request);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The approval email could not be sent. Check API Gateway SMTP settings and retry.");
        }
        log.info("Admin access request created requestId={} requesterEmail={}", request.getId(), email);
        return "Admin access request sent for approval. You will receive an email after a decision.";
    }

    public String decide(String rawToken, boolean approved) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Approval token is required");
        }
        AdminAccessRequest request = requestRepository.findByDecisionTokenHashAndStatus(sha256(rawToken), "PENDING")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Approval link is invalid or already used"));
        if (request.getExpiresAt().isBefore(Instant.now())) {
            request.setStatus("EXPIRED");
            request.setPasswordHash(null);
            request.setDecisionTokenHash(null);
            requestRepository.save(request);
            throw new ResponseStatusException(HttpStatus.GONE, "This approval link has expired");
        }

        if (approved) {
            if (adminRepository.findByEmail(request.getRequesterEmail()).isPresent()) {
                request.setStatus("REJECTED");
                request.setPasswordHash(null);
                request.setDecisionTokenHash(null);
                requestRepository.save(request);
                throw new ResponseStatusException(HttpStatus.CONFLICT, "An account now exists for this email");
            }
            Admin admin = new Admin();
            admin.setEmail(request.getRequesterEmail());
            admin.setPwd(request.getPasswordHash());
            admin.setRole("admin");
            adminRepository.save(admin);
        }

        request.setStatus(approved ? "APPROVED" : "REJECTED");
        request.setPasswordHash(null);
        request.setDecisionTokenHash(null);
        requestRepository.save(request);

        String decision = approved ? "approved" : "rejected";
        String body = approved
                ? "Your admin access request was approved. You can now log in through Admin Access."
                : "Your admin access request was not approved. Contact the store owner if you need more information.";
        try {
            mailService.send(request.getRequesterEmail(), "Admin access request " + decision, body);
        } catch (RuntimeException exception) {
            log.error("Decision notification email failed requestId={} email={}", request.getId(), request.getRequesterEmail(), exception);
        }
        log.info("Admin access request decided requestId={} requesterEmail={} approved={}",
                request.getId(), request.getRequesterEmail(), approved);
        return "Admin access request " + decision + ". The requester has been notified.";
    }

    private String normalizeEmail(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid email address is required");
        }
        return normalized;
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
