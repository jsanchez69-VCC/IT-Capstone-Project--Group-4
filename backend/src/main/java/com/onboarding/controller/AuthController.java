package com.onboarding.controller;

import com.onboarding.dto.ChangePasswordRequest;
import com.onboarding.service.AccountService;

import com.onboarding.dto.LoginRequest;
import com.onboarding.dto.LoginResponse;
import com.onboarding.dto.RegisterUserRequest;
import com.onboarding.model.User;
import com.onboarding.service.AuthService;
import com.onboarding.service.InvalidCredentialsException;
import com.onboarding.service.TokenService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final TokenService tokenService;
    private final AccountService accountService;

    public AuthController(AuthService authService, TokenService tokenService, AccountService accountService) {
        this.authService = authService;
        this.tokenService = tokenService;
        this.accountService = accountService;
    }

    // Creates a user account. Only an ADMIN may do this once access rules are enforced.
    @PostMapping("/register")
    public ResponseEntity<User> register(@Valid @RequestBody RegisterUserRequest request) {
        return ResponseEntity.ok(authService.register(request));
    }

    // Returns { token, id, username, email, role }. Send the token back as "Authorization: Bearer <token>"
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    // Who am I? Useful for the frontend to check the token is still valid after a page reload
    @GetMapping("/me")
    public ResponseEntity<User> me(Authentication authentication) {
        if (authentication == null) {
            throw new InvalidCredentialsException("Login required");
        }
        return ResponseEntity.ok(authService.getByUsername(authentication.getName()));
    }

    // { currentPassword, newPassword }
    @PutMapping("/password")
    public ResponseEntity<Map<String, String>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication,
            @RequestHeader(value = "Authorization", required = false) String header) {
        if (authentication == null) {
            throw new InvalidCredentialsException("Login required");
        }
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : null;
        accountService.changeOwnPassword(authentication.getName(), request.getCurrentPassword(),
                request.getNewPassword(), token);
        return ResponseEntity.ok(Map.of("message", "Password changed"));
    }

    // Ends the session: the token stops working
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @RequestHeader(value = "Authorization", required = false) String header) {
        if (header != null && header.startsWith("Bearer ")) {
            tokenService.revoke(header.substring(7).trim());
        }
        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }
}
