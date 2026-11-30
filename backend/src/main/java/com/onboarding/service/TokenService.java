package com.onboarding.service;

import com.onboarding.model.AuthToken;
import com.onboarding.model.Role;
import com.onboarding.model.User;
import com.onboarding.repository.AuthTokenRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Issues and checks login tokens (sent as "Authorization: Bearer <token>").
 * Only a SHA-256 hash of each token is stored, in the auth_tokens table.
 */
@Service
public class TokenService {

    private final AuthTokenRepository repository;
    private final SecureRandom random = new SecureRandom();
    private final long hoursValid;

    public TokenService(AuthTokenRepository repository, @Value("${app.token-hours:8}") long hoursValid) {
        this.repository = repository;
        this.hoursValid = hoursValid;
    }

    // Creates a new token for a user who just logged in
    public String issue(User user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expires = Instant.now().plus(hoursValid, ChronoUnit.HOURS);
        repository.deleteAll(repository.findByExpiresAtBefore(Instant.now())); // tidy up old ones
        repository.save(new AuthToken(hash(token), user.getId(), user.getUsername(), user.getRole(), expires));
        return token;
    }

    // Returns who the token belongs to, or empty if it is unknown or has expired
    public Optional<TokenInfo> validate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Optional<AuthToken> found = repository.findById(hash(token));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        AuthToken stored = found.get();
        if (stored.getExpiresAt().isBefore(Instant.now())) {
            repository.delete(stored);
            return Optional.empty();
        }
        return Optional.of(new TokenInfo(stored.getUserId(), stored.getUsername(), stored.getRole(), stored.getExpiresAt()));
    }

    // Logs the token out
    public void revoke(String token) {
        if (token != null && !token.isBlank()) {
            repository.deleteById(hash(token));
        }
    }

    // Deletes all of a user's tokens except keepToken (which can be null)
    public void revokeAllForUser(Long userId, String keepToken) {
        String keep = keepToken == null || keepToken.isBlank() ? null : hash(keepToken);
        repository.deleteAll(repository.findByUserId(userId).stream()
                .filter(t -> !t.getTokenHash().equals(keep))
                .toList());
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    public record TokenInfo(Long userId, String username, Role role, Instant expiresAt) {}
}
