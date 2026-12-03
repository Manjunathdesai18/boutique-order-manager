package com.boutique.manager.controller;

import com.boutique.manager.dto.ChangePasswordRequest;
import com.boutique.manager.dto.OtpRequest;
import com.boutique.manager.dto.OtpRequestResponse;
import com.boutique.manager.dto.PasswordResetConfirmRequest;
import com.boutique.manager.dto.RegisterCustomerRequest;
import com.boutique.manager.dto.UserDto;
import com.boutique.manager.model.AppUser;
import com.boutique.manager.service.CustomerRegistrationService;
import com.boutique.manager.service.OtpService;
import com.boutique.manager.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final UserService userService;
    private final CustomerRegistrationService customerRegistrationService;
    private final OtpService otpService;

    public AuthController(AuthenticationManager authenticationManager,
                          SecurityContextRepository securityContextRepository,
                          UserService userService,
                          CustomerRegistrationService customerRegistrationService,
                          OtpService otpService) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.userService = userService;
        this.customerRegistrationService = customerRegistrationService;
        this.otpService = otpService;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> credentials,
                                                     HttpServletRequest request,
                                                     HttpServletResponse response) {
        String username = credentials.getOrDefault("username", "").trim();
        String password = credentials.getOrDefault("password", "");

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, password));

            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            securityContextRepository.saveContext(context, request, response);

            return ResponseEntity.ok(describeUser(authentication.getName()));
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "authenticated", false,
                    "message", "Invalid username or password."
            ));
        }
    }

    /**
     * Self-service customer registration. Phone number becomes the username;
     * an existing customer profile (matched by phone) is auto-linked. On
     * success the caller is logged in immediately.
     */
    @PostMapping("/register-customer")
    public ResponseEntity<Map<String, Object>> registerCustomer(@Valid @RequestBody RegisterCustomerRequest request,
                                                                HttpServletRequest httpRequest,
                                                                HttpServletResponse httpResponse) {
        AppUser created = customerRegistrationService.registerCustomer(request);

        // Auto-login with the freshly created credentials.
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(created.getUsername(), request.password()));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        return ResponseEntity.status(HttpStatus.CREATED).body(describeUser(authentication.getName()));
    }

    /** Requests a 6-digit OTP for registration or password reset. */
    @PostMapping("/otp/request")
    public OtpRequestResponse requestOtp(@Valid @RequestBody OtpRequest request) {
        return otpService.requestOtp(request.phone(), request.purpose());
    }

    /** Verifies the reset OTP and sets a new customer password. */
    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Map<String, Object>> confirmPasswordReset(
            @Valid @RequestBody PasswordResetConfirmRequest request) {
        customerRegistrationService.resetPassword(request.phone(), request.otp(), request.newPassword());
        return ResponseEntity.ok(Map.of(
                "reset", true,
                "message", "Password updated. Please log in with your new password."
        ));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.ok(Map.of("authenticated", false));
    }

    @GetMapping("/me")
    public Map<String, Object> currentUser(Authentication authentication) {
        boolean loggedIn = authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
        if (!loggedIn) {
            return Map.of("authenticated", false);
        }
        return describeUser(authentication.getName());
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, Object>> changePassword(Authentication authentication,
                                                              @Valid @RequestBody ChangePasswordRequest request) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("changed", false, "message", "Please log in to continue."));
        }
        userService.changeOwnPassword(authentication.getName(), request);
        return ResponseEntity.ok(Map.of("changed", true));
    }

    private Map<String, Object> describeUser(String username) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authenticated", true);
        body.put("username", username);
        try {
            UserDto user = userService.findByUsername(username);
            body.put("fullName", user.fullName());
            body.put("role", user.role().name());
        } catch (RuntimeException ex) {
            body.put("fullName", username);
            body.put("role", "STAFF");
        }
        return body;
    }
}
