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
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.microservices.api.gateway.entity.EmailChangeVerification;
import com.microservices.api.gateway.external.CustomerEmailUpdate;
import com.microservices.api.gateway.external.CustomerProfileClient;
import com.microservices.api.gateway.repository.AdminRepository;
import com.microservices.api.gateway.repository.EmailChangeVerificationRepository;

import jakarta.transaction.Transactional;

@Service
public class EmailChangeService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AdminRepository accounts;
    private final EmailChangeVerificationRepository verifications;
    private final MailService mail;
    private final CustomerProfileClient customerClient;
    @Value("${app.email-verification.valid-minutes:10}") private long validMinutes;

    public EmailChangeService(AdminRepository accounts, EmailChangeVerificationRepository verifications,
            MailService mail, CustomerProfileClient customerClient) {
        this.accounts = accounts; this.verifications = verifications;
        this.mail = mail; this.customerClient = customerClient;
    }

    public String request(Authentication auth, String requestedEmail) {
        String current = current(auth);
        String next = normalize(requestedEmail);
        if (!next.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid email address");
        if (current.equals(next)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The new email matches your current email");
        if (accounts.findByEmail(next).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "That email address is already in use");
        String currentCode = String.format("%06d", RANDOM.nextInt(1_000_000));
        String newCode = String.format("%06d", RANDOM.nextInt(1_000_000));
        EmailChangeVerification row = new EmailChangeVerification();
        row.setCurrentEmail(current); row.setNewEmail(next); row.setCodeHash(hash(currentCode));
        row.setNewEmailCodeHash(hash(newCode));
        row.setCreatedAt(Instant.now()); row.setExpiresAt(Instant.now().plus(validMinutes, ChronoUnit.MINUTES));
        row.setFailedAttempts(0); row.setNewEmailFailedAttempts(0); row.setCompleted(false); verifications.save(row);
        try {
            mail.send(current, "Confirm your online shop email change", "A request was made to change your email to " + next + ". Your six-digit confirmation code is " + currentCode + ". It expires in " + validMinutes + " minutes.");
            mail.send(next, "Verify your new online shop email", "Your six-digit verification code is " + newCode + ". It expires in " + validMinutes + " minutes.");
        }
        catch (RuntimeException e) { verifications.delete(row); throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not send verification email. Check SMTP settings and retry."); }
        return "A verification code was sent to " + next + ".";
    }

    @Transactional(dontRollbackOn = ResponseStatusException.class)
    public String confirm(Authentication auth, String currentCode, String newCode) {
        String current = current(auth);
        EmailChangeVerification row = verifications.findTopByCurrentEmailAndCompletedFalseOrderByCreatedAtDesc(current)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request an email verification code first"));
        if (row.getExpiresAt().isBefore(Instant.now())) throw new ResponseStatusException(HttpStatus.GONE, "The verification code expired; request a new one");
        if (row.getFailedAttempts() >= 5 || row.getNewEmailFailedAttempts() >= 5) throw new ResponseStatusException(HttpStatus.LOCKED, "Too many incorrect codes; request new codes");
        boolean currentMatches = matches(row.getCodeHash(), currentCode);
        boolean newMatches = matches(row.getNewEmailCodeHash(), newCode);
        if (!currentMatches || !newMatches) {
            if (!currentMatches) row.setFailedAttempts(row.getFailedAttempts() + 1);
            if (!newMatches) row.setNewEmailFailedAttempts(row.getNewEmailFailedAttempts() + 1);
            verifications.save(row);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter both six-digit codes correctly");
        }
        var account = accounts.findByEmail(current).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account not found"));
        if (accounts.findByEmail(row.getNewEmail()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "That email address is already in use");
        if ("customer".equals(account.getRole())) {
            try { customerClient.updateEmail(new CustomerEmailUpdate(current, row.getNewEmail())); }
            catch (feign.FeignException.NotFound missingProfile) { /* account may not have completed profile setup */ }
            catch (RuntimeException e) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not update the customer profile. Retry after customer service is available."); }
        }
        account.setEmail(row.getNewEmail()); accounts.save(account);
        row.setCompleted(true); row.setCodeHash("USED"); verifications.save(row);
        return "Email updated. Log in again with your new email address.";
    }

    public String current(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null || "anonymousUser".equals(auth.getName()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to manage your profile");
        return normalize(auth.getName());
    }
    private String normalize(String email) { return email == null ? "" : email.trim().toLowerCase(Locale.ROOT); }
    private String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    private boolean matches(String expectedHash, String rawCode) {
        if (rawCode == null || !rawCode.matches("\\d{6}")) return false;
        return MessageDigest.isEqual(expectedHash.getBytes(StandardCharsets.UTF_8), hash(rawCode).getBytes(StandardCharsets.UTF_8));
    }
}
