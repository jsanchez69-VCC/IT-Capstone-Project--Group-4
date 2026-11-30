package com.onboarding.service;

/** Thrown when a login attempt uses a wrong username or password. Mapped to HTTP 401. */
public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException(String message) {
        super(message);
    }
}
