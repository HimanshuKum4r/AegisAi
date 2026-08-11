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

@Service
@RequiredArgsConstructor
@Slf4j
public class MonthlyResetService {

    private final BillingPeriodRepository billingPeriodRepository;
    private final DepartmentRepository departmentRepository;
    private final TenantRepository tenantRepository;

    @Value("${aegis.budget.reset-zone:UTC}")
    private String resetZone;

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

    @Transactional
    public void resetTenantBudget(UUID tenantId) {
        LocalDate today = LocalDate.now(ZoneId.of(resetZone));
        int year = today.getYear();
        int month = today.getMonthValue();

        if (billingPeriodRepository.existsCompletedReset(tenantId, year, month)) {
            log.debug("Reset already completed for tenant={}, period={}-{}", tenantId, year, month);
            return;
        }

        BillingPeriod currentPeriod = billingPeriodRepository
                .findCurrentByTenantId(tenantId)
                .orElse(null);

        if (currentPeriod != null && currentPeriod.getYear() == year && currentPeriod.getMonth() == month) {
            log.debug("Current period already exists for tenant={}, period={}-{}", tenantId, year, month);
            return;
        }

        if (currentPeriod != null) {
            currentPeriod.setCurrent(false);
            billingPeriodRepository.save(currentPeriod);
        }

        LocalDate periodStart = LocalDate.of(year, month, 1);
        LocalDate periodEnd = periodStart.with(TemporalAdjusters.lastDayOfMonth());
        Instant startInstant = periodStart.atStartOfDay(ZoneId.of(resetZone)).toInstant();
        Instant endInstant = periodEnd.plusDays(1).atStartOfDay(ZoneId.of(resetZone)).toInstant();

        List<Department> departments = departmentRepository.findAllByTenantId(tenantId);
        BigDecimal totalSpend = departments.stream()
                .map(Department::getCurrentSpend)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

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

        for (Department dept : departments) {
            if (dept.getCurrentSpend().compareTo(BigDecimal.ZERO) > 0) {
                log.info("Resetting spend for dept={} from {} to 0 (tenant={})",
                        dept.getName(), dept.getCurrentSpend(), tenantId);
            }
        }

        departmentRepository.resetAllDepartmentSpend(tenantId);

        newPeriod.setResetCompleted(true);
        billingPeriodRepository.save(newPeriod);

        log.info("Monthly budget reset completed for tenant={}, period={}-{}, totalSpend={}",
                tenantId, year, month, totalSpend);
    }
}
