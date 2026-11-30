package com.onboarding.service;

import com.onboarding.config.CurrentUser;
import com.onboarding.dto.IssueEquipmentRequest;
import com.onboarding.dto.ReturnEquipmentRequest;
import com.onboarding.dto.UpdateEquipmentRequest;
import com.onboarding.model.Employee;
import com.onboarding.model.EmployeeStatus;
import com.onboarding.model.Equipment;
import com.onboarding.model.EquipmentCondition;
import com.onboarding.model.EquipmentHistory;
import com.onboarding.model.EquipmentStatus;
import com.onboarding.repository.EmployeeRepository;
import com.onboarding.repository.EquipmentHistoryRepository;
import com.onboarding.repository.EquipmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class EquipmentService {

    private final EquipmentRepository equipmentRepository;
    private final EmployeeRepository employeeRepository;
    private final ActivityLogService activityLog;
    private final EquipmentHistoryRepository historyRepository;

    public EquipmentService(EquipmentRepository equipmentRepository,
                            EmployeeRepository employeeRepository,
                            ActivityLogService activityLog,
                            EquipmentHistoryRepository historyRepository) {
        this.equipmentRepository = equipmentRepository;
        this.employeeRepository = employeeRepository;
        this.activityLog = activityLog;
        this.historyRepository = historyRepository;
    }

    private void recordHistory(Equipment equipment, Employee employee, String eventType) {
        historyRepository.save(new EquipmentHistory(equipment, employee, eventType, CurrentUser.usernameOrAnonymous()));
    }

    // Every event for one item, newest first
    public List<EquipmentHistory> getHistoryForEquipment(Long equipmentId) {
        if (!equipmentRepository.existsById(equipmentId)) {
            throw new IllegalArgumentException("Equipment not found: " + equipmentId);
        }
        return historyRepository.findByEquipmentIdOrderByEventTimeDescIdDesc(equipmentId);
    }

    // Everything an employee has ever been issued or has returned, newest first
    public List<EquipmentHistory> getHistoryForEmployee(Long employeeId) {
        return historyRepository.findByEmployeeIdOrderByEventTimeDescIdDesc(employeeId);
    }

    public Equipment addEquipment(Equipment equipment) {
        if (equipment.getSerialNumber() == null || equipment.getSerialNumber().isBlank()) {
            throw new IllegalArgumentException("serialNumber is required");
        }
        equipment.setSerialNumber(equipment.getSerialNumber().trim());
        if (equipmentRepository.existsBySerialNumber(equipment.getSerialNumber())) {
            throw new IllegalStateException("Serial number already exists: " + equipment.getSerialNumber());
        }
        if (equipment.getCondition() == null) {
            equipment.setCondition(EquipmentCondition.GOOD);
        }
        // Who holds it and whether it is issued is set only by issuing and returning, whatever the request says
        equipment.setId(null);
        equipment.setIssuedTo(null);
        equipment.setIssuedDate(null);
        equipment.setReturnedDate(null);
        equipment.setReceiptSigned(false);
        // A brand-new item that arrives damaged is not available to issue
        equipment.setStatus(equipment.getCondition() == EquipmentCondition.DAMAGED
                ? EquipmentStatus.LOST_OR_DAMAGED
                : EquipmentStatus.AVAILABLE);
        Equipment saved = equipmentRepository.save(equipment);
        recordHistory(saved, null, "ADDED");
        activityLog.log("Added equipment " + saved.getType() + " " + saved.getSerialNumber(), "EQUIPMENT", saved.getId());
        return saved;
    }

    public List<Equipment> getAllEquipment() {
        return equipmentRepository.findAll();
    }

    public List<Equipment> getAvailableEquipment() {
        return equipmentRepository.findByStatus(EquipmentStatus.AVAILABLE);
    }

    // Equipment currently issued to the employee
    public List<Equipment> getEquipmentForEmployee(Long employeeId) {
        return equipmentRepository.findByIssuedToId(employeeId);
    }

    // Issues a piece of equipment to an employee (used during onboarding)
    public Equipment issueEquipment(IssueEquipmentRequest request) {
        Equipment equipment = equipmentRepository.findById(request.getEquipmentId())
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + request.getEquipmentId()));
        Employee employee = employeeRepository.findById(request.getEmployeeId())
                .orElseThrow(() -> new IllegalArgumentException("Employee not found: " + request.getEmployeeId()));

        if (equipment.getStatus() != EquipmentStatus.AVAILABLE) {
            throw new IllegalStateException("Equipment is not available to issue");
        }
        if (employee.getStatus() == EmployeeStatus.INACTIVE) {
            throw new IllegalStateException("Cannot issue equipment to an INACTIVE employee");
        }

        equipment.setIssuedTo(employee);
        equipment.setStatus(EquipmentStatus.ISSUED);
        equipment.setIssuedDate(LocalDate.now());
        equipment.setReturnedDate(null);
        equipment.setReceiptSigned(false);

        Equipment saved = equipmentRepository.save(equipment);
        recordHistory(saved, employee, "ISSUED");
        activityLog.log("Issued " + saved.getType() + " " + saved.getSerialNumber() + " to " + employee.getFullName(),
                "EQUIPMENT", saved.getId());
        return saved;
    }

    // Checks equipment back in (used during offboarding). The item goes back to AVAILABLE so it can be
    // issued again, unless it comes back DAMAGED, then it goes to LOST_OR_DAMAGED.
    // The optional request can record the condition and notes.
    public Equipment returnEquipment(Long equipmentId, ReturnEquipmentRequest request) {
        Equipment equipment = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));

        if (equipment.getStatus() != EquipmentStatus.ISSUED) {
            throw new IllegalStateException("Equipment is not currently issued");
        }
        if (request != null) {
            if (request.getCondition() != null) {
                equipment.setCondition(request.getCondition());
            }
            if (request.getNotes() != null) {
                equipment.setNotes(request.getNotes());
            }
        }

        Employee returnedBy = equipment.getIssuedTo(); // remembered for the history
        equipment.setReturnedDate(LocalDate.now());
        equipment.setIssuedTo(null);
        equipment.setReceiptSigned(false);
        equipment.setStatus(equipment.getCondition() == EquipmentCondition.DAMAGED
                ? EquipmentStatus.LOST_OR_DAMAGED
                : EquipmentStatus.AVAILABLE);

        Equipment saved = equipmentRepository.save(equipment);
        recordHistory(saved, returnedBy, "RETURNED");
        activityLog.log("Returned " + saved.getType() + " " + saved.getSerialNumber()
                + " (now " + saved.getStatus() + ")", "EQUIPMENT", saved.getId());
        return saved;
    }

    // Used by offboarding: checks in everything still issued to the employee. Returns how many items.
    @Transactional
    public int returnAllForEmployee(Long employeeId) {
        List<Equipment> items = equipmentRepository.findByIssuedToId(employeeId);
        int returned = 0;
        for (Equipment item : items) {
            if (item.getStatus() == EquipmentStatus.ISSUED) {
                returnEquipment(item.getId(), null);
                returned++;
            }
        }
        return returned;
    }

    // Changes the condition, notes or model of an item without issuing or returning it
    public Equipment updateEquipment(Long equipmentId, UpdateEquipmentRequest request) {
        Equipment equipment = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));

        if (request.getModel() != null) {
            equipment.setModel(request.getModel());
        }
        if (request.getNotes() != null) {
            equipment.setNotes(request.getNotes());
        }
        if (request.getCondition() != null) {
            equipment.setCondition(request.getCondition());
            // Keep the status in step with the condition for items that are not issued to someone
            if (equipment.getStatus() == EquipmentStatus.AVAILABLE
                    && request.getCondition() == EquipmentCondition.DAMAGED) {
                equipment.setStatus(EquipmentStatus.LOST_OR_DAMAGED);
            } else if (equipment.getStatus() == EquipmentStatus.LOST_OR_DAMAGED
                    && request.getCondition() != EquipmentCondition.DAMAGED) {
                equipment.setStatus(EquipmentStatus.AVAILABLE); // repaired
            }
        }
        return equipmentRepository.save(equipment);
    }

    // Confirms the employee has signed the issue/return receipt
    public Equipment signReceipt(Long equipmentId) {
        Equipment equipment = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));
        equipment.setReceiptSigned(true);
        return equipmentRepository.save(equipment);
    }
}
