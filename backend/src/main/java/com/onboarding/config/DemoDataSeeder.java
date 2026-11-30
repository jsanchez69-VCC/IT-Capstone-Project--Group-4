package com.onboarding.config;

import com.onboarding.model.Role;
import com.onboarding.model.User;
import com.onboarding.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the demo logins (admin, it, hr, employee) on startup when app.seed-demo-data=true.
 * The passwords are in the source code, so this must stay off in production.
 */
@Component
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        createIfMissing("admin", "admin@example.com", "Admin123!", Role.ADMIN);
        createIfMissing("it", "it@example.com", "It123456!", Role.IT);
        createIfMissing("hr", "hr@example.com", "Hr123456!", Role.HR);
        createIfMissing("employee", "employee@example.com", "Employee123!", Role.EMPLOYEE);
    }

    private void createIfMissing(String username, String email, String password, Role role) {
        if (!userRepository.existsByUsername(username)) {
            userRepository.save(new User(username, email, passwordEncoder.encode(password), role));
        }
    }
}
