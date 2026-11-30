package com.onboarding.dto;

import jakarta.validation.constraints.NotNull;

// Body for linking a login account to an employee: { "userId": 4 }
public class LinkUserRequest {
    @NotNull
    private Long userId;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
}
