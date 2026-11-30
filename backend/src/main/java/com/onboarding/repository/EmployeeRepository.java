package com.onboarding.repository;

import com.onboarding.model.Employee;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    // Emails are case-insensitive
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
    Optional<Employee> findByUserUsername(String username);
    // findFirst in case old data has the same email in two different cases
    Optional<Employee> findFirstByEmailIgnoreCaseOrderByIdAsc(String email);
}
