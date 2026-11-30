package com.onboarding.service;

import com.onboarding.model.Employee;
import com.onboarding.model.EmployeeStatus;
import com.onboarding.model.User;
import com.onboarding.repository.EmployeeRepository;
import com.onboarding.repository.EquipmentRepository;
import com.onboarding.repository.OnboardingProcessRepository;
import com.onboarding.repository.TicketRepository;
import com.onboarding.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final OnboardingProcessRepository processRepository;
    private final EquipmentRepository equipmentRepository;
    private final TicketRepository ticketRepository;
    private final ActivityLogService activityLog;

    public EmployeeService(EmployeeRepository employeeRepository,
                           UserRepository userRepository,
                           OnboardingProcessRepository processRepository,
                           EquipmentRepository equipmentRepository,
                           TicketRepository ticketRepository,
                           ActivityLogService activityLog) {
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.processRepository = processRepository;
        this.equipmentRepository = equipmentRepository;
        this.ticketRepository = ticketRepository;
        this.activityLog = activityLog;
    }

    public Employee createEmployee(Employee employee) {
        if (employeeRepository.existsByEmailIgnoreCase(employee.getEmail())) {
            throw new IllegalArgumentException("An employee with this email already exists");
        }
        // These are filled in by the system only, whatever the request says
        employee.setId(null);
        employee.setAccessRemoved(false);
        employee.setAccessRemovedDate(null);
        Employee saved = employeeRepository.save(employee);
        activityLog.log("Created employee " + saved.getFullName(), "EMPLOYEE", saved.getId());
        return saved;
    }

    // Optional filters: status (ACTIVE, UPCOMING or INACTIVE) and search text, which is matched against
    // name, email, job title and department (ignoring upper/lower case).
    public List<Employee> getAllEmployees(EmployeeStatus status, String search) {
        String text = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        return employeeRepository.findAll().stream()
                .filter(e -> status == null || e.getStatus() == status)
                .filter(e -> text.isEmpty()
                        || contains(e.getFullName(), text)
                        || contains(e.getEmail(), text)
                        || contains(e.getJobTitle(), text)
                        || contains(e.getDepartment(), text))
                .toList();
    }

    private static boolean contains(String value, String lowerCaseText) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerCaseText);
    }

    public Employee getEmployeeById(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found: " + id));
    }

    public Employee updateEmployee(Long id, Employee updated) {
        Employee existing = getEmployeeById(id);
        if (updated.getEmail() != null && employeeRepository.existsByEmailIgnoreCaseAndIdNot(updated.getEmail(), id)) {
            throw new IllegalArgumentException("Another employee already uses this email");
        }
        existing.setFullName(updated.getFullName());
        existing.setEmail(updated.getEmail());
        existing.setJobTitle(updated.getJobTitle());
        existing.setDepartment(updated.getDepartment());
        // The new fields are only changed when they are sent, so older requests keep working.
        // (accessRemoved is never changed here: only the offboarding checklist does that.)
        if (updated.getStartDate() != null) {
            existing.setStartDate(updated.getStartDate());
        }
        if (updated.getEndDate() != null) {
            existing.setEndDate(updated.getEndDate());
        }
        // Stored status only changes to ACTIVE or INACTIVE; UPCOMING follows from the start date
        if (updated.getStatus() == EmployeeStatus.INACTIVE) {
            existing.setStatus(EmployeeStatus.INACTIVE);
        } else if (updated.getStatus() != null && existing.getStatus() == EmployeeStatus.INACTIVE) {
            existing.setStatus(EmployeeStatus.ACTIVE); // brought back, for example a returning employee
        }
        Employee saved = employeeRepository.save(existing);
        activityLog.log("Updated employee " + saved.getFullName(), "EMPLOYEE", saved.getId());
        return saved;
    }

    // An employee that is still used by processes, equipment or tickets cannot be deleted: set them
    // INACTIVE instead (offboarding does this automatically).
    public void deleteEmployee(Long id) {
        Employee employee = getEmployeeById(id);
        if (!processRepository.findByEmployeeId(id).isEmpty()
                || !equipmentRepository.findByIssuedToId(id).isEmpty()
                || !ticketRepository.findByCreatedById(id).isEmpty()) {
            throw new IllegalStateException(
                    "Cannot delete this employee: they still have processes, equipment or tickets. "
                            + "Complete their offboarding instead, which makes them INACTIVE.");
        }
        employeeRepository.delete(employee);
        activityLog.log("Deleted employee " + employee.getFullName(), "EMPLOYEE", id);
    }

    // Links a login account to an employee so the account's /api/me/... data finds them
    public Employee linkUser(Long employeeId, Long userId) {
        Employee employee = getEmployeeById(employeeId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        Optional<Employee> alreadyLinked = employeeRepository.findByUserUsername(user.getUsername());
        if (alreadyLinked.isPresent() && !alreadyLinked.get().getId().equals(employeeId)) {
            throw new IllegalStateException("That account is already linked to another employee");
        }
        employee.setUser(user);
        Employee saved = employeeRepository.save(employee);
        activityLog.log("Linked account " + user.getUsername() + " to " + saved.getFullName(), "EMPLOYEE", saved.getId());
        return saved;
    }

    public Employee unlinkUser(Long employeeId) {
        Employee employee = getEmployeeById(employeeId);
        employee.setUser(null);
        Employee saved = employeeRepository.save(employee);
        activityLog.log("Unlinked the login account from " + saved.getFullName(), "EMPLOYEE", saved.getId());
        return saved;
    }

    // Finds the employee record that belongs to a login account. It is linked either directly
    // (employee.user) or because the employee's email matches the account's email.
    public Optional<Employee> findForUsername(String username) {
        if (username == null) {
            return Optional.empty();
        }
        Optional<Employee> linked = employeeRepository.findByUserUsername(username);
        if (linked.isPresent()) {
            return linked;
        }
        return userRepository.findByUsername(username)
                .map(User::getEmail)
                .flatMap(employeeRepository::findFirstByEmailIgnoreCaseOrderByIdAsc);
    }

    public Employee requireForUsername(String username) {
        return findForUsername(username).orElseThrow(() ->
                new IllegalArgumentException("No employee record is linked to this account"));
    }
}
