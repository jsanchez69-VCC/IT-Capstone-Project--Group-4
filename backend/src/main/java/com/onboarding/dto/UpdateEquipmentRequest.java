package com.onboarding.dto;

import com.onboarding.model.EquipmentCondition;

// Every field is optional - only the fields you send are changed
public class UpdateEquipmentRequest {
    private EquipmentCondition condition;
    private String notes;
    private String model;

    public EquipmentCondition getCondition() { return condition; }
    public void setCondition(EquipmentCondition condition) { this.condition = condition; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
}
