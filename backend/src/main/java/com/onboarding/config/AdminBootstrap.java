package com.onboarding.config;

import com.onboarding.model.Role;
import com.onboarding.model.User;
import com.onboarding.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the first admin account from app.bootstrap-admin.* (normally set through environment variables).
 * Skipped if the password is empty or the account already exists.
 */
@Component
public class AdminBootstrap implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${app.bootstrap-admin.username:}") String username,
                          @Value("${app.bootstrap-admin.email:}") String email,
                          @Value("${app.bootstrap-admin.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if (username.isBlank() || password.isBlank()) {
            return;
        }
        if (password.length() < 8) {
            throw new IllegalStateException("app.bootstrap-admin.password must be at least 8 characters");
        }
        if (!userRepository.existsByUsername(username)) {
            String mail = email.isBlank() ? username + "@example.com" : email;
            userRepository.save(new User(username, mail, passwordEncoder.encode(password), Role.ADMIN));
        }
    }
}
