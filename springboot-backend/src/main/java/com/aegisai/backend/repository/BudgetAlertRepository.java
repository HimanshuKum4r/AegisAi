package com.aegisai.backend.repository;

import com.aegisai.backend.model.BudgetAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface BudgetAlertRepository extends JpaRepository<BudgetAlert, String> {
    List<BudgetAlert> findByTenantIdOrderByCreatedAtDesc(String tenantId);
    boolean existsByDepartmentIdAndThreshold(String departmentId, int threshold);
}
