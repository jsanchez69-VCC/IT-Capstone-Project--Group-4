package com.onboarding.repository;

import com.onboarding.model.EquipmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EquipmentHistoryRepository extends JpaRepository<EquipmentHistory, Long> {
    List<EquipmentHistory> findByEquipmentIdOrderByEventTimeDescIdDesc(Long equipmentId);
    List<EquipmentHistory> findByEmployeeIdOrderByEventTimeDescIdDesc(Long employeeId);
}
