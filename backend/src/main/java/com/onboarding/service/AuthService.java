package com.onboarding.service;

import com.onboarding.dto.LoginRequest;
import com.onboarding.dto.LoginResponse;
import com.onboarding.dto.RegisterUserRequest;
import com.onboarding.model.User;
import com.onboarding.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final ActivityLogService activityLog;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       TokenService tokenService, ActivityLogService activityLog) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.activityLog = activityLog;
    }

    public User register(RegisterUserRequest request) {
        // Case-insensitive, same as MySQL's default collation
        if (userRepository.existsByUsernameIgnoreCase(request.getUsername())) {
            throw new IllegalArgumentException("Username already taken");
        }
        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new IllegalArgumentException("Email already registered");
        }
        User user = new User(
                request.getUsername(),
                request.getEmail(),
                passwordEncoder.encode(request.getPassword()),
                request.getRole()
        );
        User saved = userRepository.save(user);
        activityLog.log("Created account " + saved.getUsername() + " (" + saved.getRole() + ")", "USER", saved.getId());
        return saved;
    }

    // Verifies credentials and, if valid, returns the user together with a new login token.
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid username or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid username or password");
        }
        // Checked after the password so it doesn't reveal which usernames exist
        if (!user.isEnabled()) {
            throw new InvalidCredentialsException("This account has been disabled. Please contact an Administrator.");
        }
        return new LoginResponse(tokenService.issue(user), user);
    }

    // Finds the logged-in user by username (used by GET /api/auth/me)
    public User getByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new InvalidCredentialsException("Login required"));
    }
}
