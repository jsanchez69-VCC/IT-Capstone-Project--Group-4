package com.onboarding.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * An in-app notice for a team, for example "Onboarding started for Jane Smith" for IT.
 * Everyone with that role (and the Administrator) can see it and mark it as read.
 */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role targetRole;

    @Column(nullable = false, length = 500)
    private String message;

    // What it is about, e.g. PROCESS, TICKET, and the id of that record (optional)
    private String type;
    private Long relatedId;

    @Column(nullable = false)
    private LocalDateTime createdDate = LocalDateTime.now();

    @Column(name = "is_read", nullable = false)
    private boolean read = false;

    public Notification() {}

    public Notification(Role targetRole, String message, String type, Long relatedId) {
        this.targetRole = targetRole;
        this.message = message;
        this.type = type;
        this.relatedId = relatedId;
    }

    public Long getId() { return id; }
    public Role getTargetRole() { return targetRole; }
    public String getMessage() { return message; }
    public String getType() { return type; }
    public Long getRelatedId() { return relatedId; }
    public LocalDateTime getCreatedDate() { return createdDate; }
    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }
}
