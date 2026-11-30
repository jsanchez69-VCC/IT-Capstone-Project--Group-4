package com.onboarding.config;

import com.onboarding.model.Role;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** Small helpers: who is logged in, and with which role. */
public final class CurrentUser {

    private CurrentUser() {}

    // The username of whoever is logged in, or null when nobody is
    public static String username(Authentication authentication) {
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated()) {
            return null;
        }
        return authentication.getName();
    }

    // The role of whoever is logged in, or null when nobody is
    public static Role role(Authentication authentication) {
        if (username(authentication) == null) {
            return null;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String name = authority.getAuthority();
            if (name != null && name.startsWith("ROLE_")) {
                try {
                    return Role.valueOf(name.substring(5));
                } catch (IllegalArgumentException ignored) {
                    // not one of our roles - keep looking
                }
            }
        }
        return null;
    }

    // Username of the current request's user, for the activity log ("anonymous" when nobody is logged in)
    public static String usernameOrAnonymous() {
        String name = username(SecurityContextHolder.getContext().getAuthentication());
        return name != null ? name : "anonymous";
    }
}
