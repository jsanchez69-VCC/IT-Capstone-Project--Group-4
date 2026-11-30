package com.onboarding.controller;

import com.onboarding.dto.IssueEquipmentRequest;
import com.onboarding.dto.ReturnEquipmentRequest;
import com.onboarding.dto.UpdateEquipmentRequest;
import com.onboarding.model.Equipment;
import com.onboarding.model.EquipmentHistory;
import com.onboarding.service.EquipmentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/equipment")
public class EquipmentController {

    private final EquipmentService equipmentService;

    public EquipmentController(EquipmentService equipmentService) {
        this.equipmentService = equipmentService;
    }

    @PostMapping
    public ResponseEntity<Equipment> addEquipment(@Valid @RequestBody Equipment equipment) {
        return ResponseEntity.ok(equipmentService.addEquipment(equipment));
    }

    @GetMapping
    public ResponseEntity<List<Equipment>> getAllEquipment(@RequestParam(required = false) Integer page,
                                                              @RequestParam(required = false) Integer size) {
        return Paging.of(equipmentService.getAllEquipment(), page, size);
    }

    @GetMapping("/available")
    public ResponseEntity<List<Equipment>> getAvailableEquipment() {
        return ResponseEntity.ok(equipmentService.getAvailableEquipment());
    }

    @GetMapping("/employee/{employeeId}")
    public ResponseEntity<List<Equipment>> getEquipmentForEmployee(@PathVariable Long employeeId) {
        return ResponseEntity.ok(equipmentService.getEquipmentForEmployee(employeeId));
    }

    // Every add / issue / return of one item, newest first
    @GetMapping("/{id}/history")
    public ResponseEntity<List<EquipmentHistory>> getHistory(@PathVariable Long id) {
        return ResponseEntity.ok(equipmentService.getHistoryForEquipment(id));
    }

    // Everything one employee has been issued or has returned, newest first
    @GetMapping("/history/employee/{employeeId}")
    public ResponseEntity<List<EquipmentHistory>> getHistoryForEmployee(@PathVariable Long employeeId) {
        return ResponseEntity.ok(equipmentService.getHistoryForEmployee(employeeId));
    }

    @PostMapping("/issue")
    public ResponseEntity<Equipment> issueEquipment(@Valid @RequestBody IssueEquipmentRequest request) {
        return ResponseEntity.ok(equipmentService.issueEquipment(request));
    }

    // The body is optional, e.g. { "condition": "DAMAGED", "notes": "Cracked screen" }
    @PostMapping("/{id}/return")
    public ResponseEntity<Equipment> returnEquipment(@PathVariable Long id,
                                                     @RequestBody(required = false) ReturnEquipmentRequest request) {
        return ResponseEntity.ok(equipmentService.returnEquipment(id, request));
    }

    // Change condition / notes / model without issuing or returning, e.g. { "condition": "FAIR" }
    @PatchMapping("/{id}")
    public ResponseEntity<Equipment> updateEquipment(@PathVariable Long id,
                                                     @RequestBody UpdateEquipmentRequest request) {
        return ResponseEntity.ok(equipmentService.updateEquipment(id, request));
    }

    @PostMapping("/{id}/sign-receipt")
    public ResponseEntity<Equipment> signReceipt(@PathVariable Long id) {
        return ResponseEntity.ok(equipmentService.signReceipt(id));
    }
}
