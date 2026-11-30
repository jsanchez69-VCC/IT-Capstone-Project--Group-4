package com.onboarding.dto;

import com.onboarding.model.EquipmentCondition;

// Optional body for returning equipment, e.g. { "condition": "DAMAGED", "notes": "Cracked screen" }
public class ReturnEquipmentRequest {
    private EquipmentCondition condition;
    private String notes;

    public EquipmentCondition getCondition() { return condition; }
    public void setCondition(EquipmentCondition condition) { this.condition = condition; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
