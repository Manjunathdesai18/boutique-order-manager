package com.boutique.manager.repository;

import com.boutique.manager.model.MeasurementHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MeasurementHistoryRepository extends JpaRepository<MeasurementHistory, Long> {
    List<MeasurementHistory> findByCustomerIdOrderByRecordedAtDesc(Long customerId);
}
