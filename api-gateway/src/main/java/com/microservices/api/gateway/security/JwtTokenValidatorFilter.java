package com.microservices.api.gateway.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;

import org.springframework.core.env.Environment;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class JwtTokenValidatorFilter extends OncePerRequestFilter {

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		
		String jwt = request.getHeader(ApplicationConstants.JWT_HEADER);
		
		if(null != jwt) {
			try {
				Environment environment = getEnvironment();
				if(null != environment) {
					
					String secret = environment.getProperty(ApplicationConstants.JWT_SECRET_KEY, 
										ApplicationConstants.JWT_SECRET_DEFAULT_VALUE);
					SecretKey secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
					
					if(null != secretKey) {
						
						Claims claims = Jwts.parserBuilder()
								.setSigningKey(secretKey)
								.build()
								.parseClaimsJws(jwt)
								.getBody();
						
						String username = String.valueOf(claims.get("username"));
						String authorities = String.valueOf(claims.get("authorities"));
						
						Authentication authentication = new UsernamePasswordAuthenticationToken(username, null,
								AuthorityUtils.commaSeparatedStringToAuthorityList(authorities));
						
						SecurityContextHolder.getContext().setAuthentication(authentication);
					}
							
				}
				
			}catch(Exception exception) {
				throw new BadCredentialsException("Invalid token came");
			}
		}
		filterChain.doFilter(request, response);
	}
	
	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
		return request.getServletPath().equals("/register/admin")
				|| request.getServletPath().equals("/register/customer")
				|| request.getServletPath().equals("/login/admin")
				|| request.getServletPath().equals("/login/customer");
//		return false; //returning false means the filter will work for that false condition
	}

}
