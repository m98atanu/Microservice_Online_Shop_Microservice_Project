package com.microservices.api.gateway.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Writes one sanitized gateway access line after request authentication and handling complete. */
public class AccessLogFilter extends OncePerRequestFilter {
    private static final Logger ACCESS_LOG = LoggerFactory.getLogger("ACCESS_LOG");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        long startedAt = System.currentTimeMillis();
        try {
            filterChain.doFilter(request, response);
        } finally {
            String path = sanitize(request.getRequestURI(), 2048);
            String email = authenticatedEmail();
            if (email == null) email = basicAuthEmail(request.getHeader("Authorization"));
            Object registeredEmail = request.getAttribute("accessLogEmail");
            if (email == null && registeredEmail instanceof String) email = (String) registeredEmail;
            email = sanitize(email == null || email.isBlank() ? "anonymous" : email, 254);
            ACCESS_LOG.info("email={} method={} path={} status={} durationMs={}", email,
                    request.getMethod(), path, response.getStatus(), System.currentTimeMillis() - startedAt);
        }
    }

    private String authenticatedEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) return null;
        return authentication.getName();
    }

    private String basicAuthEmail(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, "Basic ", 0, 6)) return null;
        try {
            String credentials = new String(Base64.getDecoder().decode(authorization.substring(6).trim()),
                    StandardCharsets.UTF_8);
            int separator = credentials.indexOf(':');
            return separator > 0 ? credentials.substring(0, separator) : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private String sanitize(String value, int maxLength) {
        if (value == null) return "";
        String sanitized = value.replaceAll("[\\r\\n\\t]", " ").trim();
        return sanitized.length() > maxLength ? sanitized.substring(0, maxLength) : sanitized;
    }
}
