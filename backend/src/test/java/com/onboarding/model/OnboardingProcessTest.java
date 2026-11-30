package com.onboarding.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** The process status and progress are worked out from the checklist tasks (SRS section 6). */
class OnboardingProcessTest {

    private OnboardingProcess processWithTasks(int count) {
        OnboardingProcess process = new OnboardingProcess(new Employee(), ProcessType.ONBOARDING, LocalDate.now());
        for (int i = 0; i < count; i++) {
            process.getTasks().add(new ChecklistTask(process, "Task " + i, "IT"));
        }
        return process;
    }

    @Test
    void noTasksTouchedMeansNotStarted() {
        OnboardingProcess process = processWithTasks(3);
        process.recalculateStatus();
        assertEquals(ProcessStatus.NOT_STARTED, process.getStatus());
        assertEquals(0, process.getProgressPercent());
        assertNull(process.getCompletedDate());
    }

    @Test
    void oneTaskStartedMeansInProgress() {
        OnboardingProcess process = processWithTasks(3);
        process.getTasks().get(0).setStatus(TaskStatus.IN_PROGRESS);
        process.recalculateStatus();
        assertEquals(ProcessStatus.IN_PROGRESS, process.getStatus());
        assertEquals(0, process.getCompletedTasks());
    }

    @Test
    void someTasksDoneShowsProgress() {
        OnboardingProcess process = processWithTasks(7);
        process.getTasks().get(0).setStatus(TaskStatus.DONE);
        process.recalculateStatus();
        assertEquals(ProcessStatus.IN_PROGRESS, process.getStatus());
        assertEquals(1, process.getCompletedTasks());
        assertEquals(14, process.getProgressPercent());
    }

    @Test
    void allTasksDoneMeansCompletedWithDate() {
        OnboardingProcess process = processWithTasks(3);
        process.getTasks().forEach(t -> t.setStatus(TaskStatus.DONE));
        process.recalculateStatus();
        assertEquals(ProcessStatus.COMPLETED, process.getStatus());
        assertEquals(100, process.getProgressPercent());
        assertEquals(LocalDate.now(), process.getCompletedDate());
    }

    @Test
    void reopeningATaskClearsTheCompletedDate() {
        OnboardingProcess process = processWithTasks(2);
        process.getTasks().forEach(t -> t.setStatus(TaskStatus.DONE));
        process.recalculateStatus();
        process.getTasks().get(1).setStatus(TaskStatus.PENDING);
        process.recalculateStatus();
        assertEquals(ProcessStatus.IN_PROGRESS, process.getStatus());
        assertNull(process.getCompletedDate());
    }
}
