package com.aegisai.backend.repository;

import com.aegisai.backend.domain.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByName(String name);

    @Query("SELECT r FROM Role r WHERE r.isSystem = true OR r.tenantId = :tenantId")
    List<Role> findAllAvailableForTenant(@Param("tenantId") UUID tenantId);

    @Query("SELECT r FROM Role r WHERE r.tenantId = :tenantId AND r.isSystem = false")
    List<Role> findCustomRolesByTenant(@Param("tenantId") UUID tenantId);

    boolean existsByNameAndTenantId(String name, UUID tenantId);
}
