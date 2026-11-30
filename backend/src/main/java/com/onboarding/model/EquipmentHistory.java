package com.onboarding.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * One event in an equipment item's life (added, issued, returned). The values are copied in as plain
 * fields, not links, so the history stays readable even if the employee or item changes later.
 */
@Entity
@Table(name = "equipment_history")
public class EquipmentHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long equipmentId;
    private String equipmentType;
    private String serialNumber;

    private Long employeeId;
    private String employeeName;

    @Column(nullable = false)
    private String eventType; // ADDED, ISSUED, RETURNED

    private String conditionAtEvent;
    private String resultingStatus;
    private String performedBy;

    @Column(nullable = false)
    private LocalDateTime eventTime = LocalDateTime.now();

    public EquipmentHistory() {}

    public EquipmentHistory(Equipment equipment, Employee employee, String eventType, String performedBy) {
        this.equipmentId = equipment.getId();
        this.equipmentType = equipment.getType() == null ? null : equipment.getType().toString();
        this.serialNumber = equipment.getSerialNumber();
        if (employee != null) {
            this.employeeId = employee.getId();
            this.employeeName = employee.getFullName();
        }
        this.eventType = eventType;
        this.conditionAtEvent = equipment.getCondition() == null ? null : equipment.getCondition().name();
        this.resultingStatus = equipment.getStatus() == null ? null : equipment.getStatus().name();
        this.performedBy = performedBy;
    }

    public Long getId() { return id; }
    public Long getEquipmentId() { return equipmentId; }
    public String getEquipmentType() { return equipmentType; }
    public String getSerialNumber() { return serialNumber; }
    public Long getEmployeeId() { return employeeId; }
    public String getEmployeeName() { return employeeName; }
    public String getEventType() { return eventType; }
    public String getConditionAtEvent() { return conditionAtEvent; }
    public String getResultingStatus() { return resultingStatus; }
    public String getPerformedBy() { return performedBy; }
    public LocalDateTime getEventTime() { return eventTime; }
}
