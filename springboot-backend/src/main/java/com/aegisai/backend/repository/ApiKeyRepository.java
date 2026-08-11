package com.aegisai.backend.repository;

import com.aegisai.backend.domain.entity.ApiKey;
import com.aegisai.backend.domain.enums.ApiKeyStatus;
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
public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {

    Optional<ApiKey> findByKeyHash(String keyHash);

    @Query("SELECT k FROM ApiKey k WHERE k.id = :id AND k.tenant.id = :tenantId")
    Optional<ApiKey> findByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Query("SELECT k FROM ApiKey k WHERE k.tenant.id = :tenantId")
    Page<ApiKey> findAllByTenantId(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query("SELECT k FROM ApiKey k WHERE k.user.id = :userId AND k.status = :status")
    List<ApiKey> findAllByUserIdAndStatus(@Param("userId") UUID userId, @Param("status") ApiKeyStatus status);

    @Query("SELECT k FROM ApiKey k WHERE k.tenant.id = :tenantId AND k.status = 'ACTIVE' ORDER BY k.createdAt DESC")
    List<ApiKey> findActiveKeysByTenant(@Param("tenantId") UUID tenantId);

    boolean existsByKeyHashAndStatus(String keyHash, ApiKeyStatus status);

    @Query("SELECT COUNT(k) FROM ApiKey k WHERE k.tenant.id = :tenantId AND k.status = :status")
    long countByTenantIdAndStatus(@Param("tenantId") UUID tenantId, @Param("status") ApiKeyStatus status);
}
