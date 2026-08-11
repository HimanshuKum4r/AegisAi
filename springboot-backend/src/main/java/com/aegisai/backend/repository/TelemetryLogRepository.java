package com.aegisai.backend.repository;

import com.aegisai.backend.domain.entity.TelemetryLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface TelemetryLogRepository extends JpaRepository<TelemetryLog, UUID> {

    Page<TelemetryLog> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    @Query("SELECT t FROM TelemetryLog t WHERE t.tenantId = :tenantId AND t.createdAt BETWEEN :startDate AND :endDate")
    List<TelemetryLog> findByTenantIdAndDateRange(
            @Param("tenantId") UUID tenantId,
            @Param("startDate") Instant startDate,
            @Param("endDate") Instant endDate);

    long countByTenantIdAndHasPiiTrue(UUID tenantId);
    long countByTenantIdAndHasSecretsTrue(UUID tenantId);
    long countByTenantIdAndHasInjectionTrue(UUID tenantId);

    @Query(value = """
            SELECT date_trunc('day', created_at) as date,
                   COUNT(*) as request_count,
                   SUM(cost_usd) as total_cost,
                   AVG(latency_ms) as avg_latency,
                   SUM(CASE WHEN action_taken = 'BLOCK' THEN 1 ELSE 0 END) as blocked_count
            FROM telemetry_logs
            WHERE tenant_id = :tenantId AND created_at >= :since
            GROUP BY date_trunc('day', created_at)
            ORDER BY date
            """, nativeQuery = true)
    List<Object[]> getDailyStatsByTenant(@Param("tenantId") UUID tenantId, @Param("since") Instant since);

    @Query(value = """
            SELECT model, provider,
                   COUNT(*) as request_count,
                   SUM(cost_usd) as total_cost,
                   AVG(latency_ms) as avg_latency
            FROM telemetry_logs
            WHERE tenant_id = :tenantId AND created_at >= :since
            GROUP BY model, provider
            ORDER BY request_count DESC
            """, nativeQuery = true)
    List<Object[]> getModelStatsByTenant(@Param("tenantId") UUID tenantId, @Param("since") Instant since);
}
