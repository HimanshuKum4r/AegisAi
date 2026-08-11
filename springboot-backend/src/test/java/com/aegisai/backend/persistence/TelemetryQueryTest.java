package com.aegisai.backend.persistence;

import com.aegisai.backend.domain.entity.*;
import com.aegisai.backend.domain.enums.*;
import com.aegisai.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class TelemetryQueryTest extends AbstractIntegrationTest {

    @Autowired private TenantRepository tenantRepo;
    @Autowired private TelemetryLogRepository telemetryRepo;

    private Tenant tenant;

    @BeforeEach
    void setUp() {
        tenant = tenantRepo.save(Tenant.builder()
                .name("Query Test " + UUID.randomUUID().toString().substring(0, 8))
                .domain("query-" + UUID.randomUUID().toString().substring(0, 8) + ".example.com")
                .slug("query-" + UUID.randomUUID().toString().substring(0, 8))
                .plan("ENTERPRISE").budgetLimit(new BigDecimal("50000")).build());

        for (int i = 0; i < 15; i++) {
            telemetryRepo.save(TelemetryLog.builder()
                    .tenantId(tenant.getId())
                    .provider("openai").model("gpt-4")
                    .promptTokens(50 + i * 10).completionTokens(25 + i * 5)
                    .totalTokens(75 + i * 15)
                    .costUsd(new BigDecimal("0.001").multiply(BigDecimal.valueOf(i + 1)))
                    .latencyMs(500 + i * 100L)
                    .actionTaken(i % 3 == 0 ? PolicyAction.BLOCK : PolicyAction.ALLOW)
                    .hasPii(i % 5 == 0)
                    .hasSecrets(i % 7 == 0)
                    .scanResults(List.of())
                    .build());
        }
        telemetryRepo.flush();
    }

    @Test
    void paginatedQueryShouldReturnCorrectPageSize() {
        Page<TelemetryLog> page = telemetryRepo
                .findAllByTenantIdOrderByCreatedAtDesc(tenant.getId(), PageRequest.of(0, 5));

        assertThat(page.getTotalElements()).isEqualTo(15);
        assertThat(page.getContent()).hasSize(5);
    }

    @Test
    void dateRangeQueryShouldFilterCorrectly() {
        Instant start = Instant.now().minus(1, ChronoUnit.HOURS);
        Instant end = Instant.now().plus(1, ChronoUnit.HOURS);

        List<TelemetryLog> results = telemetryRepo
                .findByTenantIdAndDateRange(tenant.getId(), start, end);

        assertThat(results).hasSize(15);
        assertThat(results).allMatch(t -> t.getTenantId().equals(tenant.getId()));
    }

    @Test
    void piiCountShouldBeAccurate() {
        long piiCount = telemetryRepo.countByTenantIdAndHasPiiTrue(tenant.getId());
        assertThat(piiCount).isEqualTo(3);
    }

    @Test
    void secretsCountShouldBeAccurate() {
        // i % 7 == 0 for i=0..14 -> i=0, i=7, i=14 -> 3 records with hasSecrets=true
        long secretsCount = telemetryRepo.countByTenantIdAndHasSecretsTrue(tenant.getId());
        assertThat(secretsCount).isEqualTo(3);
    }

    @Test
    void dailyStatsNativeQueryShouldWork() {
        Instant since = Instant.now().minus(1, ChronoUnit.DAYS);
        List<Object[]> stats = telemetryRepo.getDailyStatsByTenant(tenant.getId(), since);

        assertThat(stats).isNotEmpty();
        Object[] firstDay = stats.get(0);
        assertThat(firstDay[1]).isEqualTo(15L);
    }

    @Test
    void modelStatsNativeQueryShouldWork() {
        Instant since = Instant.now().minus(1, ChronoUnit.DAYS);
        List<Object[]> stats = telemetryRepo.getModelStatsByTenant(tenant.getId(), since);

        assertThat(stats).isNotEmpty();
        Object[] openaiStats = stats.get(0);
        assertThat(openaiStats[0]).isEqualTo("gpt-4");
        assertThat(openaiStats[1]).isEqualTo("openai");
        assertThat(openaiStats[2]).isEqualTo(15L);
    }
}
