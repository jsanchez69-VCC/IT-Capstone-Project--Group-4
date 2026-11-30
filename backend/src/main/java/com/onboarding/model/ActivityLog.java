package com.onboarding.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One line of the activity log: who did what, and when. Written automatically by the services. */
@Entity
@Table(name = "activity_log")
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String username;

    @Column(nullable = false, length = 500)
    private String action;

    private String entityType;
    private Long entityId;

    @Column(nullable = false)
    private LocalDateTime timestamp = LocalDateTime.now();

    public ActivityLog() {}

    public ActivityLog(String username, String action, String entityType, Long entityId) {
        this.username = username;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getAction() { return action; }
    public String getEntityType() { return entityType; }
    public Long getEntityId() { return entityId; }
    public LocalDateTime getTimestamp() { return timestamp; }
}
