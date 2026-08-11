package com.aegisai.backend.repository;

import com.aegisai.backend.domain.entity.BudgetAlert;
import com.aegisai.backend.domain.enums.BudgetAlertStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface BudgetAlertRepository extends JpaRepository<BudgetAlert, UUID> {

    Page<BudgetAlert> findAllByTenant_IdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    List<BudgetAlert> findAllByDepartment_IdAndStatus(UUID departmentId, BudgetAlertStatus status);

    @Query("SELECT b FROM BudgetAlert b LEFT JOIN FETCH b.department WHERE b.tenant.id = :tenantId AND b.status = :status ORDER BY b.createdAt DESC")
    List<BudgetAlert> findActiveAlertsByTenant(@Param("tenantId") UUID tenantId, @Param("status") BudgetAlertStatus status);

    @Query("SELECT b FROM BudgetAlert b LEFT JOIN FETCH b.department WHERE b.tenant.id = :tenantId AND b.status = com.aegisai.backend.domain.enums.BudgetAlertStatus.ACTIVE ORDER BY b.createdAt DESC")
    List<BudgetAlert> findActiveAlertsByTenant(@Param("tenantId") UUID tenantId);

    boolean existsByDepartment_IdAndThresholdAndStatus(UUID departmentId, int threshold, BudgetAlertStatus status);

    long countByTenant_IdAndStatus(UUID tenantId, BudgetAlertStatus status);
}
