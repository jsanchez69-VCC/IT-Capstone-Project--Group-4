package com.onboarding.controller;

import com.onboarding.config.CurrentUser;
import com.onboarding.model.ChecklistTask;
import com.onboarding.model.Employee;
import com.onboarding.model.Equipment;
import com.onboarding.model.OnboardingProcess;
import com.onboarding.model.Ticket;
import com.onboarding.service.EmployeeService;
import com.onboarding.service.EquipmentService;
import com.onboarding.service.InvalidCredentialsException;
import com.onboarding.service.OnboardingProcessService;
import com.onboarding.service.TicketService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Self-service endpoints. Everything is limited to the logged-in user's own employee record,
 * found through employee.user or a matching email.
 */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final EmployeeService employeeService;
    private final TicketService ticketService;
    private final OnboardingProcessService processService;
    private final EquipmentService equipmentService;

    public MeController(EmployeeService employeeService,
                        TicketService ticketService,
                        OnboardingProcessService processService,
                        EquipmentService equipmentService) {
        this.employeeService = employeeService;
        this.ticketService = ticketService;
        this.processService = processService;
        this.equipmentService = equipmentService;
    }

    private static String requireUsername(Authentication authentication) {
        String username = CurrentUser.username(authentication);
        if (username == null) {
            throw new InvalidCredentialsException("Login required");
        }
        return username;
    }

    // My employee record (400 if no employee record is linked to this account)
    @GetMapping("/employee")
    public ResponseEntity<Employee> myEmployee(Authentication authentication) {
        return ResponseEntity.ok(employeeService.requireForUsername(requireUsername(authentication)));
    }

    // Tickets I submitted
    @GetMapping("/tickets")
    public ResponseEntity<List<Ticket>> myTickets(Authentication authentication) {
        return ResponseEntity.ok(ticketService.getTicketsForUser(requireUsername(authentication)));
    }

    // My onboarding/offboarding processes, with tasks and progress
    @GetMapping("/processes")
    public ResponseEntity<List<OnboardingProcess>> myProcesses(Authentication authentication) {
        Employee employee = employeeService.requireForUsername(requireUsername(authentication));
        return ResponseEntity.ok(processService.getProcessesForEmployee(employee.getId()));
    }

    // All my checklist tasks in one list
    @GetMapping("/tasks")
    public ResponseEntity<List<ChecklistTask>> myTasks(Authentication authentication) {
        Employee employee = employeeService.requireForUsername(requireUsername(authentication));
        return ResponseEntity.ok(processService.getTasksForEmployee(employee.getId()));
    }

    // Equipment currently issued to me
    @GetMapping("/equipment")
    public ResponseEntity<List<Equipment>> myEquipment(Authentication authentication) {
        Employee employee = employeeService.requireForUsername(requireUsername(authentication));
        return ResponseEntity.ok(equipmentService.getEquipmentForEmployee(employee.getId()));
    }
}
