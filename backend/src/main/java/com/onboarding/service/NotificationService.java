package com.onboarding.service;

import com.onboarding.model.Notification;
import com.onboarding.model.Role;
import com.onboarding.repository.NotificationRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * In-app notices for a team. Other services call notifyRole(...) (for example HR starts an onboarding,
 * so IT is told). A person sees the notices for their own role; the Administrator sees all of them.
 */
@Service
public class NotificationService {

    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    public void notifyRole(Role role, String message, String type, Long relatedId) {
        repository.save(new Notification(role, message, type, relatedId));
    }

    // role == null means the access rules are switched off (testing), so everything is shown
    public List<Notification> listFor(Role role, boolean unreadOnly) {
        List<Notification> all = (role == null || role == Role.ADMIN)
                ? repository.findAllByOrderByCreatedDateDescIdDesc()
                : repository.findByTargetRoleOrderByCreatedDateDescIdDesc(role);
        return unreadOnly ? all.stream().filter(n -> !n.isRead()).toList() : all;
    }

    public Notification markRead(Long id, Role role) {
        Notification notification = repository.findById(id)
                .filter(n -> role == null || role == Role.ADMIN || n.getTargetRole() == role)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found: " + id));
        notification.setRead(true);
        return repository.save(notification);
    }

    // Marks everything this person can see as read. Returns how many changed.
    public int markAllRead(Role role) {
        List<Notification> unread = listFor(role, true);
        unread.forEach(n -> n.setRead(true));
        repository.saveAll(unread);
        return unread.size();
    }
}
