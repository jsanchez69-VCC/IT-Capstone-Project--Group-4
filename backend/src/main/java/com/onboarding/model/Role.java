package com.onboarding.model;

public enum Role {
    ADMIN,      // Administrator: full access, including user accounts
    IT,         // IT support: equipment, tickets, checklist tasks
    HR,         // HR: employee records, starting onboarding/offboarding, checklist tasks
    EMPLOYEE    // Regular employee: can log in and submit help desk tickets
}
