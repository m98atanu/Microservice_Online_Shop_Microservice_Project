package com.microservices.api.gateway.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.microservices.api.gateway.entity.Admin;
import com.microservices.api.gateway.repository.AdminRepository;
import com.microservices.api.gateway.service.AdminAccessRequestService;
import com.microservices.api.gateway.model.AdminAccessRequestPayload;
import com.microservices.api.gateway.model.AdminDecisionPayload;
import com.microservices.api.gateway.model.SignupVerificationPayload;
import com.microservices.api.gateway.service.SignupVerificationService;

@RestController
public class AdminController {
	private static final Logger log = LoggerFactory.getLogger(AdminController.class);
	
	@Autowired
	private AdminRepository adminRepo;
	
	@Autowired PasswordEncoder passwordEncoder;
	@Autowired AdminAccessRequestService adminAccessRequestService;
	@Autowired SignupVerificationService signupVerificationService;
	
	@PostMapping("/register/admin")
	public ResponseEntity<String> addAdmin(@RequestBody AdminAccessRequestPayload payload, HttpServletRequest request){
		request.setAttribute("accessLogEmail", payload.getEmail());
		SignupVerificationPayload signup = new SignupVerificationPayload();
		signup.setEmail(payload.getEmail()); signup.setPassword(payload.getPassword()); signup.setReason(payload.getReason());
		return ResponseEntity.accepted().body(signupVerificationService.request("admin", signup));
	}

	@PostMapping("/register/admin/verify")
	public ResponseEntity<String> verifyAdminEmail(@RequestBody SignupVerificationPayload payload, HttpServletRequest request) {
		request.setAttribute("accessLogEmail", payload.getEmail());
		return ResponseEntity.accepted().body(signupVerificationService.confirm("admin", payload));
	}

	@PostMapping("/admin/approval/decision")
	public ResponseEntity<String> decideAdminRequest(@RequestBody AdminDecisionPayload payload) {
		return ResponseEntity.ok(adminAccessRequestService.decide(payload.getToken(), payload.isApproved()));
	}

	@PostMapping("/register/customer")
	public ResponseEntity<String> registerCustomer(@RequestBody SignupVerificationPayload payload, HttpServletRequest request){
		request.setAttribute("accessLogEmail", payload.getEmail());
		return ResponseEntity.accepted().body(signupVerificationService.request("customer", payload));
	}

	@PostMapping("/register/customer/verify")
	public ResponseEntity<String> verifyCustomerEmail(@RequestBody SignupVerificationPayload payload, HttpServletRequest request) {
		request.setAttribute("accessLogEmail", payload.getEmail());
		return ResponseEntity.status(HttpStatus.CREATED).body(signupVerificationService.confirm("customer", payload));
	}

	private void validateNewAccount(String email, String password) {
		if (email == null || email.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is required");
		}
		if (password == null || password.length() < 8) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least 8 characters");
		}
		adminRepo.findByEmail(email.trim().toLowerCase()).ifPresent(existing -> {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists for this email address");
		});
	}
	
	//Its a demo page. it is secured and nothing else
	@GetMapping("/demo/secured")
	public String demo() {
		return "you are viewing secured page";
	}

	//Here after register admin need to log in to get the jwt in client application's header
	//ONLY ADMIN IS ALLOWED TO ADD PRODUCT IN DATABASE
	@GetMapping("/login/admin")
	public String loginAdmin(org.springframework.security.core.Authentication authentication) {
		ensureRole(authentication, "admin");
		return "you are successfully logged in";
	}

	@GetMapping("/login/customer")
	public String customerLogin(org.springframework.security.core.Authentication authentication) {
		ensureRole(authentication, "customer");
		return "you are successfully logged in";
	}

	private void ensureRole(org.springframework.security.core.Authentication authentication, String requiredRole) {
		if (authentication == null || authentication.getAuthorities().stream()
				.noneMatch(authority -> requiredRole.equals(authority.getAuthority()))) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Credentials do not match the requested account type");
		}
	}
}
