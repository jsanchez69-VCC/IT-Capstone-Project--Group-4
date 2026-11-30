package com.onboarding.service;

import com.onboarding.dto.StartProcessRequest;
import com.onboarding.model.*;
import com.onboarding.repository.ChecklistTaskRepository;
import com.onboarding.repository.EmployeeRepository;
import com.onboarding.repository.OnboardingProcessRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class OnboardingProcessService {

    private final OnboardingProcessRepository processRepository;
    private final ChecklistTaskRepository taskRepository;
    private final EmployeeRepository employeeRepository;
    private final EquipmentService equipmentService;
    private final ActivityLogService activityLog;
    private final NotificationService notifications;
    private final AccountService accountService;

    public OnboardingProcessService(OnboardingProcessRepository processRepository,
                                     ChecklistTaskRepository taskRepository,
                                     EmployeeRepository employeeRepository,
                                     EquipmentService equipmentService,
                                     ActivityLogService activityLog,
                                     NotificationService notifications,
                                     AccountService accountService) {
        this.processRepository = processRepository;
        this.taskRepository = taskRepository;
        this.employeeRepository = employeeRepository;
        this.equipmentService = equipmentService;
        this.activityLog = activityLog;
        this.notifications = notifications;
        this.accountService = accountService;
    }

    // One default checklist item: what to do, which team does it, and what the system does when it is done
    private record DefaultTask(String description, String assignedTo, TaskAction action) {
        DefaultTask(String description, String assignedTo) {
            this(description, assignedTo, TaskAction.NONE);
        }
    }

    // Default checklists (from the Phase 2 checklist examples). Change the wording here once the team
    // agrees on the final lists. Used when the caller doesn't supply custom tasks.
    private static final List<DefaultTask> DEFAULT_ONBOARDING_TASKS = List.of(
            new DefaultTask("Create employee account", "HR"),
            new DefaultTask("Prepare laptop", "IT"),
            new DefaultTask("Create email", "IT"),
            new DefaultTask("Grant required system access", "IT"),
            new DefaultTask("Assign equipment", "IT"),
            new DefaultTask("Provide credentials/instructions", "IT"),
            new DefaultTask("Confirm employee setup", "HR")
    );

    private static final List<DefaultTask> DEFAULT_OFFBOARDING_TASKS = List.of(
            new DefaultTask("Disable employee account", "IT"),
            new DefaultTask("Remove system access", "IT", TaskAction.REMOVE_ACCESS),
            new DefaultTask("Collect company equipment (laptop, phone, iPad)", "IT", TaskAction.RETURN_EQUIPMENT),
            new DefaultTask("Recover other company property", "HR"),
            new DefaultTask("Transfer files if necessary", "IT"),
            new DefaultTask("Confirm all access removed", "IT")
    );

    @Transactional
    public OnboardingProcess startProcess(StartProcessRequest request) {
        Employee employee = employeeRepository.findById(request.getEmployeeId())
                .orElseThrow(() -> new IllegalArgumentException("Employee not found: " + request.getEmployeeId()));

        if (request.getTaskDescriptions() != null) {
            for (String description : request.getTaskDescriptions()) {
                if (description == null || description.isBlank()) {
                    throw new IllegalArgumentException("Task descriptions cannot be empty");
                }
                if (description.trim().length() > 255) {
                    throw new IllegalArgumentException("Task descriptions can be at most 255 characters");
                }
            }
        }

        LocalDate startDate = request.getStartDate() != null ? request.getStartDate() : LocalDate.now();
        if (request.getEndDate() != null && request.getEndDate().isBefore(startDate)) {
            throw new IllegalArgumentException("End date cannot be before start date");
        }

        // Only one unfinished process of each type per employee, and no new work for someone already INACTIVE
        boolean alreadyOpen = processRepository.findByEmployeeId(employee.getId()).stream()
                .anyMatch(existing -> existing.getType() == request.getType()
                        && existing.getStatus() != ProcessStatus.COMPLETED);
        if (alreadyOpen) {
            throw new IllegalStateException("This employee already has an unfinished "
                    + request.getType() + " process");
        }
        if (employee.getStatus() == EmployeeStatus.INACTIVE) {
            throw new IllegalStateException("This employee is INACTIVE. Set them ACTIVE again before starting a new process");
        }

        OnboardingProcess process = new OnboardingProcess(employee, request.getType(), startDate);
        process.setEndDate(request.getEndDate());
        process = processRepository.save(process);

        boolean custom = request.getTaskDescriptions() != null && !request.getTaskDescriptions().isEmpty();
        if (custom) {
            for (String description : request.getTaskDescriptions()) {
                addTask(process, new DefaultTask(description.trim(), null));
            }
        } else {
            List<DefaultTask> defaults = request.getType() == ProcessType.ONBOARDING
                    ? DEFAULT_ONBOARDING_TASKS : DEFAULT_OFFBOARDING_TASKS;
            for (DefaultTask task : defaults) {
                addTask(process, task);
            }
        }

        // Keep the employee record in step with the process dates
        if (request.getType() == ProcessType.ONBOARDING && employee.getStartDate() == null) {
            employee.setStartDate(startDate);
            employeeRepository.save(employee);
        } else if (request.getType() == ProcessType.OFFBOARDING && request.getEndDate() != null) {
            employee.setEndDate(request.getEndDate());
            employeeRepository.save(employee);
        }

        process.recalculateStatus();
        process = processRepository.save(process);

        activityLog.log("Started " + request.getType() + " for " + employee.getFullName(), "PROCESS", process.getId());
        notifications.notifyRole(Role.IT, request.getType() + " started for " + employee.getFullName()
                + " (start " + startDate + "). Please check the IT tasks.", "PROCESS", process.getId());
        return process;
    }

    private void addTask(OnboardingProcess process, DefaultTask task) {
        ChecklistTask saved = taskRepository.save(
                new ChecklistTask(process, task.description(), task.assignedTo(), task.action()));
        process.getTasks().add(saved); // so the response includes the checklist
    }

    public List<OnboardingProcess> getAllProcesses() {
        return processRepository.findAll();
    }

    public OnboardingProcess getProcessById(Long id) {
        return processRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Process not found: " + id));
    }

    public List<OnboardingProcess> getProcessesForEmployee(Long employeeId) {
        return processRepository.findByEmployeeId(employeeId);
    }

    // Updates a single checklist task's status, recalculates the overall process status, and for
    // offboarding processes does the follow-up work (return equipment, record access removal,
    // mark the employee INACTIVE once everything is done).
    @Transactional
    public ChecklistTask updateTaskStatus(Long taskId, TaskStatus newStatus) {
        ChecklistTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Task not found: " + taskId));
        TaskStatus oldStatus = task.getStatus();
        task.setStatus(newStatus);
        taskRepository.save(task);

        OnboardingProcess process = task.getProcess();
        ProcessStatus statusBefore = process.getStatus();
        process.recalculateStatus();

        if (process.getType() == ProcessType.OFFBOARDING) {
            applyOffboardingEffects(process, task, oldStatus, statusBefore);
        }

        processRepository.save(process);

        activityLog.log("Task \"" + task.getDescription() + "\" set to " + newStatus, "TASK", task.getId());
        if (process.getStatus() == ProcessStatus.COMPLETED && statusBefore != ProcessStatus.COMPLETED) {
            String who = process.getEmployee().getFullName();
            String text = process.getType() + " for " + who + " is complete";
            notifications.notifyRole(Role.HR, text, "PROCESS", process.getId());
            activityLog.log(text, "PROCESS", process.getId());
        }
        return task;
    }

    private void applyOffboardingEffects(OnboardingProcess process, ChecklistTask task,
                                         TaskStatus oldStatus, ProcessStatus statusBefore) {
        Employee employee = process.getEmployee();

        if (task.getStatus() == TaskStatus.DONE && oldStatus != TaskStatus.DONE) {
            if (task.getAction() == TaskAction.RETURN_EQUIPMENT) {
                equipmentService.returnAllForEmployee(employee.getId());
            } else if (task.getAction() == TaskAction.REMOVE_ACCESS) {
                markAccessRemoved(employee);
                accountService.disableForOffboarding(employee);
            }
        }

        if (process.getStatus() == ProcessStatus.COMPLETED && statusBefore != ProcessStatus.COMPLETED) {
            // Offboarding finished: the employee is no longer active and has no access
            employee.setStatus(EmployeeStatus.INACTIVE);
            if (employee.getEndDate() == null) {
                employee.setEndDate(process.getEndDate() != null ? process.getEndDate() : LocalDate.now());
            }
            markAccessRemoved(employee);
            accountService.disableForOffboarding(employee); // covers custom checklists too
        } else if (statusBefore == ProcessStatus.COMPLETED && process.getStatus() != ProcessStatus.COMPLETED) {
            employee.setStatus(EmployeeStatus.ACTIVE); // a task was reopened
        }
        employeeRepository.save(employee);
    }

    private void markAccessRemoved(Employee employee) {
        if (!employee.isAccessRemoved()) {
            employee.setAccessRemoved(true);
            employee.setAccessRemovedDate(LocalDate.now());
        }
    }

    public List<ChecklistTask> getTasksForProcess(Long processId) {
        return taskRepository.findByProcessId(processId);
    }

    // Every checklist task from every process of one employee (used by the employee self-service view)
    public List<ChecklistTask> getTasksForEmployee(Long employeeId) {
        return processRepository.findByEmployeeId(employeeId).stream()
                .flatMap(p -> p.getTasks().stream())
                .toList();
    }
}
