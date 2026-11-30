package com.onboarding.model;

/**
 * What the employee list shows:
 *  - UPCOMING: the start date is still in the future (works out automatically, never stored)
 *  - ACTIVE:   working at the company
 *  - INACTIVE: set automatically when an offboarding process is completed
 */
public enum EmployeeStatus {
    ACTIVE,
    UPCOMING,
    INACTIVE
}
