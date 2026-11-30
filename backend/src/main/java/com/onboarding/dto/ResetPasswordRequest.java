package com.onboarding.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Body for an Administrator setting someone's new password: { "newPassword": "..." }
public class ResetPasswordRequest {
    @NotBlank
    @Size(min = 8, message = "must be at least 8 characters")
    private String newPassword;

    public String getNewPassword() { return newPassword; }
    public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
}
