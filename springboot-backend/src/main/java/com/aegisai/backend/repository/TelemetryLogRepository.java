package com.aegisai.backend.repository;

import com.aegisai.backend.model.TelemetryLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TelemetryLogRepository extends JpaRepository<TelemetryLog, String> {
    List<TelemetryLog> findByTenantIdOrderByTimestampDesc(String tenantId);
    List<TelemetryLog> findByDepartmentId(String departmentId);
}
