package com.onboarding.model;

/**
 * Something the system does by itself when a checklist task is marked DONE.
 * Most tasks are NONE (the task is only tracked, a person does the real work).
 */
public enum TaskAction {
    NONE,
    RETURN_EQUIPMENT, // offboarding: every item still issued to the employee is checked back in
    REMOVE_ACCESS     // offboarding: the employee record is marked "access removed" with today's date
}
