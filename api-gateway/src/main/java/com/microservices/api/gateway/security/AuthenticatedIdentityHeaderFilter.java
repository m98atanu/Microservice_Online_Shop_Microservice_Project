package com.microservices.api.gateway.security;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/** Adds a gateway-verified identity header to requests routed to backend services. */
public class AuthenticatedIdentityHeaderFilter extends OncePerRequestFilter {
    private static final String IDENTITY_HEADER = "X-Authenticated-Email";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            filterChain.doFilter(request, response);
            return;
        }
        filterChain.doFilter(new IdentityHeaderRequest(request, authentication.getName()), response);
    }

    private static final class IdentityHeaderRequest extends HttpServletRequestWrapper {
        private final String email;

        private IdentityHeaderRequest(HttpServletRequest request, String email) {
            super(request);
            this.email = email;
        }

        @Override
        public String getHeader(String name) {
            return IDENTITY_HEADER.equalsIgnoreCase(name) ? email : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return IDENTITY_HEADER.equalsIgnoreCase(name)
                    ? Collections.enumeration(List.of(email)) : super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            List<String> names = new ArrayList<>(Collections.list(super.getHeaderNames()));
            if (names.stream().noneMatch(IDENTITY_HEADER::equalsIgnoreCase)) names.add(IDENTITY_HEADER);
            return Collections.enumeration(names);
        }
    }
}
