package com.aegisai.backend.repository;

import com.aegisai.backend.domain.entity.BillingPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BillingPeriodRepository extends JpaRepository<BillingPeriod, UUID> {

    @Query("SELECT bp FROM BillingPeriod bp WHERE bp.tenantId = :tenantId AND bp.isCurrent = true")
    Optional<BillingPeriod> findCurrentByTenantId(@Param("tenantId") UUID tenantId);

    @Query("SELECT bp FROM BillingPeriod bp WHERE bp.tenantId = :tenantId AND bp.year = :year AND bp.month = :month")
    Optional<BillingPeriod> findByTenantIdAndYearMonth(@Param("tenantId") UUID tenantId, @Param("year") int year, @Param("month") int month);

    @Transactional
    @Modifying
    @Query("UPDATE BillingPeriod bp SET bp.isCurrent = false WHERE bp.tenantId = :tenantId AND bp.isCurrent = true")
    int closeCurrentPeriod(@Param("tenantId") UUID tenantId);

    @Query("SELECT CASE WHEN COUNT(bp) > 0 THEN true ELSE false END FROM BillingPeriod bp WHERE bp.tenantId = :tenantId AND bp.year = :year AND bp.month = :month AND bp.resetCompleted = true")
    boolean existsCompletedReset(@Param("tenantId") UUID tenantId, @Param("year") int year, @Param("month") int month);
}
