package com.onboarding.dto;

import com.onboarding.model.Role;
import com.onboarding.model.User;

// What the frontend gets after a successful login. The token must be sent back
// with later requests as the header  Authorization: Bearer <token>
public class LoginResponse {
    private final String token;
    private final Long id;
    private final String username;
    private final String email;
    private final Role role;

    public LoginResponse(String token, User user) {
        this.token = token;
        this.id = user.getId();
        this.username = user.getUsername();
        this.email = user.getEmail();
        this.role = user.getRole();
    }

    public String getToken() { return token; }
    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public Role getRole() { return role; }
}
