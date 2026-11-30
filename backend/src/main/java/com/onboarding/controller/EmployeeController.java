package com.onboarding.controller;

import com.onboarding.dto.LinkUserRequest;
import com.onboarding.model.Employee;
import com.onboarding.model.EmployeeStatus;
import com.onboarding.service.EmployeeService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @PostMapping
    public ResponseEntity<Employee> createEmployee(@Valid @RequestBody Employee employee) {
        return ResponseEntity.ok(employeeService.createEmployee(employee));
    }

    // List all employees. Optional filters: ?status=ACTIVE|UPCOMING|INACTIVE, ?search=text, and ?page=0&size=20 for paging
    @GetMapping
    public ResponseEntity<List<Employee>> getAllEmployees(@RequestParam(required = false) EmployeeStatus status,
                                                          @RequestParam(required = false) String search,
                                                          @RequestParam(required = false) Integer page,
                                                          @RequestParam(required = false) Integer size) {
        return Paging.of(employeeService.getAllEmployees(status, search), page, size);
    }

    // Connects a login account to this employee (Admin only), so /api/me/... works for that account
    @PostMapping("/{id}/link-user")
    public ResponseEntity<Employee> linkUser(@PathVariable Long id, @Valid @RequestBody LinkUserRequest request) {
        return ResponseEntity.ok(employeeService.linkUser(id, request.getUserId()));
    }

    @DeleteMapping("/{id}/link-user")
    public ResponseEntity<Employee> unlinkUser(@PathVariable Long id) {
        return ResponseEntity.ok(employeeService.unlinkUser(id));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Employee> getEmployee(@PathVariable Long id) {
        return ResponseEntity.ok(employeeService.getEmployeeById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Employee> updateEmployee(@PathVariable Long id, @Valid @RequestBody Employee employee) {
        return ResponseEntity.ok(employeeService.updateEmployee(id, employee));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteEmployee(@PathVariable Long id) {
        employeeService.deleteEmployee(id);
        return ResponseEntity.noContent().build();
    }
}
