package com.aegisai.backend.repository;

import com.aegisai.backend.domain.entity.Department;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DepartmentRepository extends JpaRepository<Department, UUID> {

    @Query("SELECT d FROM Department d WHERE d.tenant.id = :tenantId")
    List<Department> findAllByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT d FROM Department d WHERE d.tenant.id = :tenantId")
    Page<Department> findAllByTenantId(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query("SELECT d FROM Department d WHERE d.id = :id AND d.tenant.id = :tenantId")
    Optional<Department> findByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Query("SELECT CASE WHEN COUNT(d) > 0 THEN true ELSE false END FROM Department d WHERE d.name = :name AND d.tenant.id = :tenantId")
    boolean existsByNameAndTenantId(@Param("name") String name, @Param("tenantId") UUID tenantId);

    @Query("SELECT COUNT(d) FROM Department d WHERE d.tenant.id = :tenantId")
    long countByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT d FROM Department d WHERE d.tenant.id = :tenantId AND d.isActive = true ORDER BY d.name")
    List<Department> findActiveDepartments(@Param("tenantId") UUID tenantId);

    @Transactional
    @Modifying
    @Query("UPDATE Department d SET d.currentSpend = d.currentSpend + :cost WHERE d.id = :departmentId AND d.tenant.id = :tenantId")
    int incrementDepartmentSpend(@Param("departmentId") UUID departmentId, @Param("tenantId") UUID tenantId, @Param("cost") BigDecimal cost);

    @Transactional
    @Modifying
    @Query("UPDATE Department d SET d.currentSpend = 0.0 WHERE d.tenant.id = :tenantId")
    int resetAllDepartmentSpend(@Param("tenantId") UUID tenantId);
}
