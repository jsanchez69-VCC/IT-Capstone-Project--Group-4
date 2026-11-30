package com.onboarding.service;

import com.onboarding.model.Employee;
import com.onboarding.model.Role;
import com.onboarding.model.User;
import com.onboarding.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Password changes and enabling/disabling accounts. Disabling an account also deletes its tokens,
 * so the user is logged out right away. Offboarding calls disableForOffboarding().
 */
@Service
public class AccountService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final ActivityLogService activityLog;
    private final NotificationService notifications;

    public AccountService(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService,
                          ActivityLogService activityLog, NotificationService notifications) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.activityLog = activityLog;
        this.notifications = notifications;
    }

    public List<User> listAll() {
        return userRepository.findAll();
    }

    public User getById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + id));
    }

    // Logs out the user's other sessions but keeps currentToken working
    @Transactional
    public void changeOwnPassword(String username, String currentPassword, String newPassword, String currentToken) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new InvalidCredentialsException("Login required"));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("The new password must be different from the current one");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        tokenService.revokeAllForUser(user.getId(), currentToken);
        activityLog.log("Changed own password", "USER", user.getId());
    }

    // Admin reset, e.g. for a forgotten password. Logs the user out everywhere.
    @Transactional
    public User resetPassword(Long userId, String newPassword) {
        User user = getById(userId);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        User saved = userRepository.save(user);
        tokenService.revokeAllForUser(saved.getId(), null);
        activityLog.log("Reset the password of " + saved.getUsername(), "USER", saved.getId());
        return saved;
    }

    // Not allowed on your own account or on the last enabled admin
    @Transactional
    public User disable(Long userId, String byUsername) {
        User user = getById(userId);
        if (user.getUsername().equals(byUsername)) {
            throw new IllegalStateException("You cannot disable your own account");
        }
        if (isLastEnabledAdmin(user)) {
            throw new IllegalStateException("This is the last enabled Administrator account and cannot be disabled");
        }
        return disableAccount(user, "Disabled account " + user.getUsername());
    }

    @Transactional
    public User enable(Long userId) {
        User user = getById(userId);
        if (!user.isEnabled()) {
            user.setDisabledAt(null);
            user = userRepository.save(user);
            activityLog.log("Enabled account " + user.getUsername(), "USER", user.getId());
        }
        return user;
    }

    // Disables the employee's login (linked account or same email). Skips the last enabled admin
    // so nobody gets locked out, and tells IT instead.
    @Transactional
    public void disableForOffboarding(Employee employee) {
        Optional<User> account = Optional.ofNullable(employee.getUser())
                .or(() -> Optional.ofNullable(employee.getEmail()).flatMap(userRepository::findFirstByEmailIgnoreCaseOrderByIdAsc));
        if (account.isEmpty() || !account.get().isEnabled()) {
            return;
        }
        User user = account.get();
        if (isLastEnabledAdmin(user)) {
            String text = "Offboarding of " + employee.getFullName() + ": login account " + user.getUsername()
                    + " was NOT disabled because it is the last enabled Administrator. Create another Administrator first.";
            notifications.notifyRole(Role.IT, text, "USER", user.getId());
            activityLog.log(text, "USER", user.getId());
            return;
        }
        disableAccount(user, "Disabled login account " + user.getUsername() + " (offboarding of " + employee.getFullName() + ")");
        notifications.notifyRole(Role.IT, "Login account " + user.getUsername() + " was disabled (offboarding of "
                + employee.getFullName() + ")", "USER", user.getId());
    }

    private User disableAccount(User user, String logText) {
        if (user.isEnabled()) {
            user.setDisabledAt(LocalDateTime.now());
            user = userRepository.save(user);
            activityLog.log(logText, "USER", user.getId());
        }
        tokenService.revokeAllForUser(user.getId(), null);
        return user;
    }

    private boolean isLastEnabledAdmin(User user) {
        return user.getRole() == Role.ADMIN && user.isEnabled()
                && userRepository.countByRoleAndDisabledAtIsNull(Role.ADMIN) <= 1;
    }
}
