package com.aegisai.backend.service;

import com.aegisai.backend.domain.entity.BillingPeriod;
import com.aegisai.backend.domain.entity.Department;
import com.aegisai.backend.repository.BillingPeriodRepository;
import com.aegisai.backend.repository.DepartmentRepository;
import com.aegisai.backend.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;

/**
 * Monthly budget reset service.
 *
 * Uses a persisted billing_periods table for restart-safety and idempotency.
 * On each scheduled execution:
 *  1. Checks if a new billing period is needed for each active tenant
 *  2. Closes the old period (sets isCurrent=false)
 *  3. Creates the new period (isCurrent=true)
 *  4. Resets currentSpend to 0 for all departments in the tenant
 *
 * Idempotent: running twice for the same period won't reset twice
 * because we check resetCompleted before resetting.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MonthlyResetService {

    private final BillingPeriodRepository billingPeriodRepository;
    private final DepartmentRepository departmentRepository;
    private final TenantRepository tenantRepository;

    @Value("${aegis.budget.reset-zone:UTC}")
    private String resetZone;

    /**
     * Scheduled to run at 00:05 on the 1st of every month.
     * 5 minutes after midnight ensures any in-flight requests from the old month
     * have completed before we reset.
     */
    @Scheduled(cron = "${aegis.budget.monthly-reset-cron:0 0 5 1 * *}", zone = "${aegis.budget.reset-zone:UTC}")
    public void performMonthlyReset() {
        log.info("Monthly budget reset job starting at {}", Instant.now());

        List<Department> allDepts = departmentRepository.findAll();
        java.util.Set<UUID> tenantIds = new java.util.HashSet<>();
        for (Department dept : allDepts) {
            tenantIds.add(dept.getTenant().getId());
        }

        for (UUID tenantId : tenantIds) {
            try {
                resetTenantBudget(tenantId);
            } catch (Exception e) {
                log.error("Failed to reset budget for tenant {}: {}", tenantId, e.getMessage());
            }
        }

        log.info("Monthly budget reset job completed at {}", Instant.now());
    }

    /**
     * Reset a single tenant's departments for the new billing period.
     * Idempotent: won't reset if the period's resetCompleted flag is already true.
     */
    @Transactional
    public void resetTenantBudget(UUID tenantId) {
        LocalDate today = LocalDate.now(ZoneId.of(resetZone));
        int year = today.getYear();
        int month = today.getMonthValue();

        // Check if we already completed the reset for this period
        if (billingPeriodRepository.existsCompletedReset(tenantId, year, month)) {
            log.debug("Reset already completed for tenant={}, period={}-{}", tenantId, year, month);
            return;
        }

        // Find or create current period
        BillingPeriod currentPeriod = billingPeriodRepository
                .findCurrentByTenantId(tenantId)
                .orElse(null);

        if (currentPeriod != null && currentPeriod.getYear() == year && currentPeriod.getMonth() == month) {
            log.debug("Current period already exists for tenant={}, period={}-{}", tenantId, year, month);
            return;
        }

        // Close any existing current period
        if (currentPeriod != null) {
            currentPeriod.setCurrent(false);
            billingPeriodRepository.save(currentPeriod);
        }

        // Calculate period boundaries
        LocalDate periodStart = LocalDate.of(year, month, 1);
        LocalDate periodEnd = periodStart.with(TemporalAdjusters.lastDayOfMonth());
        Instant startInstant = periodStart.atStartOfDay(ZoneId.of(resetZone)).toInstant();
        Instant endInstant = periodEnd.plusDays(1).atStartOfDay(ZoneId.of(resetZone)).toInstant();

        // Snapshot total spend from all departments before reset
        List<Department> departments = departmentRepository.findAllByTenantId(tenantId);
        BigDecimal totalSpend = departments.stream()
                .map(Department::getCurrentSpend)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Create new billing period
        BillingPeriod newPeriod = BillingPeriod.builder()
                .tenantId(tenantId)
                .year(year)
                .month(month)
                .periodStart(startInstant)
                .periodEnd(endInstant)
                .isCurrent(true)
                .resetCompleted(false)
                .totalSpend(totalSpend)
                .build();
        billingPeriodRepository.save(newPeriod);

        // Reset all department currentSpend to zero
        for (Department dept : departments) {
            if (dept.getCurrentSpend().compareTo(BigDecimal.ZERO) > 0) {
                log.info("Resetting spend for dept={} from {} to 0 (tenant={})",
                        dept.getName(), dept.getCurrentSpend(), tenantId);
            }
        }

        // Atomic reset: use SQL UPDATE instead of load-modify-save
        departmentRepository.resetAllDepartmentSpend(tenantId);

        // Mark reset as completed
        newPeriod.setResetCompleted(true);
        billingPeriodRepository.save(newPeriod);

        log.info("Monthly budget reset completed for tenant={}, period={}-{}, totalSpend={}",
                tenantId, year, month, totalSpend);
    }
}
