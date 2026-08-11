package com.aegisai.backend.repository;

import com.aegisai.backend.domain.entity.Policy;
import com.aegisai.backend.domain.enums.PolicyCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PolicyRepository extends JpaRepository<Policy, UUID> {

    @Query("SELECT p FROM Policy p WHERE p.tenant.id = :tenantId")
    List<Policy> findAllByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT p FROM Policy p WHERE p.tenant.id = :tenantId")
    Page<Policy> findAllByTenantId(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query("SELECT p FROM Policy p WHERE p.id = :id AND p.tenant.id = :tenantId")
    Optional<Policy> findByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Query("SELECT p FROM Policy p WHERE p.tenant.id = :tenantId AND p.isActive = true ORDER BY p.priority ASC")
    List<Policy> findActivePoliciesByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT p FROM Policy p WHERE p.tenant.id = :tenantId AND p.isActive = true AND p.category = :category ORDER BY p.priority ASC")
    List<Policy> findActivePoliciesByCategory(@Param("tenantId") UUID tenantId, @Param("category") PolicyCategory category);

    @Query("SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END FROM Policy p WHERE p.name = :name AND p.tenant.id = :tenantId")
    boolean existsByNameAndTenantId(@Param("name") String name, @Param("tenantId") UUID tenantId);

    @Query("SELECT COUNT(p) FROM Policy p WHERE p.tenant.id = :tenantId AND p.isActive = :isActive")
    long countByTenantIdAndIsActive(@Param("tenantId") UUID tenantId, @Param("isActive") boolean isActive);
}
