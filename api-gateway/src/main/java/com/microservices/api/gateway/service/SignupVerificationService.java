package com.microservices.api.gateway.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.microservices.api.gateway.entity.Admin;
import com.microservices.api.gateway.entity.SignupVerification;
import com.microservices.api.gateway.model.SignupVerificationPayload;
import com.microservices.api.gateway.repository.AdminRepository;
import com.microservices.api.gateway.repository.SignupVerificationRepository;

@Service
public class SignupVerificationService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final SignupVerificationRepository verifications;
    private final AdminRepository accounts;
    private final PasswordEncoder passwords;
    private final MailService mail;
    private final AdminAccessRequestService adminRequests;
    @Value("${app.email-verification.valid-minutes:10}") private long validMinutes;

    public SignupVerificationService(SignupVerificationRepository verifications, AdminRepository accounts,
            PasswordEncoder passwords, MailService mail, AdminAccessRequestService adminRequests) {
        this.verifications = verifications; this.accounts = accounts; this.passwords = passwords;
        this.mail = mail; this.adminRequests = adminRequests;
    }

    public String request(String accountType, SignupVerificationPayload payload) {
        String type = accountType.toLowerCase(Locale.ROOT);
        if (!type.equals("admin") && !type.equals("customer")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown account type");
        String email = normalize(payload.getEmail());
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid email address");
        if (payload.getPassword() == null || payload.getPassword().length() < 8) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least 8 characters");
        String name = payload.getCustomerName() == null ? "" : payload.getCustomerName().trim();
        String reason = payload.getReason() == null ? "" : payload.getReason().trim();
        if (type.equals("customer") && name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
        if (type.equals("admin") && (reason.length() < 10 || reason.length() > 2000)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Explain why admin access is needed (10 to 2000 characters)");
        if (accounts.findByEmail(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists for this email address");

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        SignupVerification row = new SignupVerification();
        row.setEmail(email); row.setAccountType(type); row.setCodeHash(hash(code)); row.setPasswordHash(passwords.encode(payload.getPassword()));
        row.setCustomerName(name); row.setAdminReason(reason); row.setCreatedAt(Instant.now());
        row.setExpiresAt(Instant.now().plus(validMinutes, ChronoUnit.MINUTES)); row.setFailedAttempts(0);
        verifications.deleteByEmailAndAccountType(email, type);
        row = verifications.save(row);
        try { mail.send(email, "Verify your online shop account email", "Your six-digit verification code is " + code + ". It expires in " + validMinutes + " minutes."); }
        catch (RuntimeException e) { verifications.delete(row); throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not send verification email. Check mail settings and retry."); }
        return "A verification code was sent to " + email + ". Enter it to complete account creation.";
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public String confirm(String accountType, SignupVerificationPayload payload) {
        String type = accountType.toLowerCase(Locale.ROOT);
        String email = normalize(payload.getEmail());
        SignupVerification row = verifications.findTopByEmailAndAccountTypeOrderByCreatedAtDesc(email, type)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request an email verification code first"));
        if (row.getExpiresAt().isBefore(Instant.now())) throw new ResponseStatusException(HttpStatus.GONE, "Verification code expired. Request a new code.");
        if (row.getFailedAttempts() >= 5) throw new ResponseStatusException(HttpStatus.LOCKED, "Too many incorrect codes. Request a new code.");
        if (payload.getCode() == null || !payload.getCode().matches("\\d{6}") || !MessageDigest.isEqual(row.getCodeHash().getBytes(StandardCharsets.UTF_8), hash(payload.getCode()).getBytes(StandardCharsets.UTF_8))) {
            row.setFailedAttempts(row.getFailedAttempts() + 1); verifications.save(row);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incorrect verification code");
        }
        if (accounts.findByEmail(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists for this email address");
        String result;
        if (type.equals("customer")) {
            Admin customer = new Admin(); customer.setEmail(email); customer.setPwd(row.getPasswordHash()); customer.setRole("customer");
            accounts.save(customer);
            result = "Email verified and customer account created. Please log in.";
        } else {
            result = adminRequests.requestAccessVerified(email, row.getAdminReason(), row.getPasswordHash());
        }
        verifications.delete(row);
        return result;
    }

    private String normalize(String email) { return email == null ? "" : email.trim().toLowerCase(Locale.ROOT); }
    private String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("SHA-256 is unavailable", e); }
    }
}
