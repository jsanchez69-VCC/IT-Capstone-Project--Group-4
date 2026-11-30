package com.onboarding.repository;

import com.onboarding.model.AuthToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface AuthTokenRepository extends JpaRepository<AuthToken, String> {
    List<AuthToken> findByExpiresAtBefore(Instant time);
    List<AuthToken> findByUserId(Long userId);
}
