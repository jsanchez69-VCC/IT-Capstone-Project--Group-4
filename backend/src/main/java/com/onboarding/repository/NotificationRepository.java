package com.onboarding.repository;

import com.onboarding.model.Notification;
import com.onboarding.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findAllByOrderByCreatedDateDescIdDesc();
    List<Notification> findByTargetRoleOrderByCreatedDateDescIdDesc(Role role);
}
