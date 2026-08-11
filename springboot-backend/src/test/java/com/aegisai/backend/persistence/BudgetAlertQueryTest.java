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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class BudgetAlertQueryTest extends AbstractIntegrationTest {

    @Autowired private TenantRepository tenantRepo;
    @Autowired private DepartmentRepository deptRepo;
    @Autowired private BudgetAlertRepository alertRepo;

    private Tenant tenant;
    private Department deptA;
    private Department deptB;

    @BeforeEach
    void setUp() {
        tenant = tenantRepo.save(Tenant.builder()
                .name("Budget Test").domain("budget.example.com").slug("budget")
                .plan("ENTERPRISE").budgetLimit(new BigDecimal("20000")).build());

        deptA = deptRepo.save(Department.builder()
                .tenant(tenant).name("Engineering")
                .budgetLimit(new BigDecimal("10000"))
                .monthlyBudget(new BigDecimal("5000"))
                .build());

        deptB = deptRepo.save(Department.builder()
                .tenant(tenant).name("Marketing")
                .budgetLimit(new BigDecimal("5000"))
                .monthlyBudget(new BigDecimal("2500"))
                .build());

        alertRepo.save(BudgetAlert.builder()
                .tenant(tenant).department(deptA)
                .threshold(80).message("Eng 80%")
                .currentSpend(new BigDecimal("4000"))
                .budgetLimit(new BigDecimal("5000"))
                .status(BudgetAlertStatus.ACTIVE).build());

        alertRepo.save(BudgetAlert.builder()
                .tenant(tenant).department(deptA)
                .threshold(50).message("Eng 50%")
                .currentSpend(new BigDecimal("2500"))
                .budgetLimit(new BigDecimal("5000"))
                .status(BudgetAlertStatus.ACKNOWLEDGED).build());

        alertRepo.save(BudgetAlert.builder()
                .tenant(tenant).department(deptB)
                .threshold(80).message("Mkt 80%")
                .currentSpend(new BigDecimal("2000"))
                .budgetLimit(new BigDecimal("2500"))
                .status(BudgetAlertStatus.ACTIVE).build());

        alertRepo.save(BudgetAlert.builder()
                .tenant(tenant).department(deptB)
                .threshold(95).message("Mkt 95% resolved")
                .currentSpend(new BigDecimal("2375"))
                .budgetLimit(new BigDecimal("2500"))
                .status(BudgetAlertStatus.RESOLVED).build());

        alertRepo.flush();
    }

    @Test
    void paginatedQueryByTenantShouldWork() {
        Page<BudgetAlert> page = alertRepo
                .findAllByTenant_IdOrderByCreatedAtDesc(tenant.getId(), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(4);
    }

    @Test
    void findActiveByDepartmentShouldFilterCorrectly() {
        List<BudgetAlert> activeEng = alertRepo
                .findAllByDepartment_IdAndStatus(deptA.getId(), BudgetAlertStatus.ACTIVE);

        assertThat(activeEng).hasSize(1);
        assertThat(activeEng.get(0).getMessage()).isEqualTo("Eng 80%");
    }

    @Test
    void findActiveAlertsByTenantShouldFetchDepartment() {
        List<BudgetAlert> activeAlerts = alertRepo.findActiveAlertsByTenant(tenant.getId(), BudgetAlertStatus.ACTIVE);

        assertThat(activeAlerts).hasSize(2);
        assertThat(activeAlerts).allMatch(a -> a.getStatus() == BudgetAlertStatus.ACTIVE);
        assertThat(activeAlerts).allSatisfy(a -> assertThat(a.getDepartment()).isNotNull());
    }

    @Test
    void countByStatusShouldBeAccurate() {
        long activeCount = alertRepo.countByTenant_IdAndStatus(tenant.getId(), BudgetAlertStatus.ACTIVE);
        long ackCount = alertRepo.countByTenant_IdAndStatus(tenant.getId(), BudgetAlertStatus.ACKNOWLEDGED);

        assertThat(activeCount).isEqualTo(2);
        assertThat(ackCount).isEqualTo(1);
    }
}
