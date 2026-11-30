package com.onboarding.controller;

import com.onboarding.dto.ResetPasswordRequest;
import com.onboarding.model.User;
import com.onboarding.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Admin-only account management. */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final AccountService service;

    public UserController(AccountService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<User>> list(@RequestParam(required = false) Integer page,
                                           @RequestParam(required = false) Integer size) {
        return Paging.of(service.listAll(), page, size);
    }

    @GetMapping("/{id}")
    public ResponseEntity<User> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PostMapping("/{id}/disable")
    public ResponseEntity<User> disable(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(service.disable(id, authentication == null ? null : authentication.getName()));
    }

    @PostMapping("/{id}/enable")
    public ResponseEntity<User> enable(@PathVariable Long id) {
        return ResponseEntity.ok(service.enable(id));
    }

    // { "newPassword": "..." }
    @PostMapping("/{id}/reset-password")
    public ResponseEntity<User> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(service.resetPassword(id, request.getNewPassword()));
    }
}
