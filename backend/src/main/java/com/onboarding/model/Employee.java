package com.onboarding.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;

@Entity
@Table(name = "employees")
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false)
    private String fullName;

    @Email
    @Column(nullable = false, unique = true)
    private String email;

    private String jobTitle;

    private String department;

    // Optional link to a login account, since not every employee record needs system access
    @OneToOne
    @JoinColumn(name = "user_id")
    private User user;

    // First working day. Filled in when an onboarding process starts if it is still empty.
    private LocalDate startDate;

    // Last working day. Filled in when an offboarding process starts or completes.
    private LocalDate endDate;

    // Stored as ACTIVE or INACTIVE only. UPCOMING is worked out from the start date (see getStatus).
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EmployeeStatus status = EmployeeStatus.ACTIVE;

    // Set by the offboarding checklist ("Remove system access" step or process completion)
    private boolean accessRemoved = false;
    private LocalDate accessRemovedDate;

    public Employee() {}

    public Employee(String fullName, String email, String jobTitle, String department) {
        this.fullName = fullName;
        this.email = email;
        this.jobTitle = jobTitle;
        this.department = department;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }

    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    // INACTIVE once offboarded; UPCOMING while the start date is still in the future; otherwise ACTIVE
    public EmployeeStatus getStatus() {
        if (status == EmployeeStatus.INACTIVE) {
            return EmployeeStatus.INACTIVE;
        }
        if (startDate != null && startDate.isAfter(LocalDate.now())) {
            return EmployeeStatus.UPCOMING;
        }
        return EmployeeStatus.ACTIVE;
    }

    // UPCOMING cannot be set by hand: it follows from the start date
    public void setStatus(EmployeeStatus status) {
        this.status = (status == null || status == EmployeeStatus.UPCOMING) ? EmployeeStatus.ACTIVE : status;
    }

    public boolean isAccessRemoved() { return accessRemoved; }
    public void setAccessRemoved(boolean accessRemoved) { this.accessRemoved = accessRemoved; }

    public LocalDate getAccessRemovedDate() { return accessRemovedDate; }
    public void setAccessRemovedDate(LocalDate accessRemovedDate) { this.accessRemovedDate = accessRemovedDate; }
}
