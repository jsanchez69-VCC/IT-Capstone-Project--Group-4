package com.onboarding.model;

import jakarta.persistence.*;

import java.time.Instant;

/** A login token kept in the database (only its SHA-256 hash), so logins survive a restart. */
@Entity
@Table(name = "auth_tokens")
public class AuthToken {

    @Id
    @Column(length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String username;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private Instant expiresAt;

    public AuthToken() {}

    public AuthToken(String tokenHash, Long userId, String username, Role role, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.username = username;
        this.role = role;
        this.expiresAt = expiresAt;
    }

    public String getTokenHash() { return tokenHash; }
    public Long getUserId() { return userId; }
    public String getUsername() { return username; }
    public Role getRole() { return role; }
    public Instant getExpiresAt() { return expiresAt; }
}
