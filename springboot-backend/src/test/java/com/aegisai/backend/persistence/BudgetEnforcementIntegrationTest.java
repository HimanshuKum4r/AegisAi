package com.aegisai.backend.persistence;

import com.aegisai.backend.domain.entity.Department;
import com.aegisai.backend.domain.entity.Tenant;
import com.aegisai.backend.repository.DepartmentRepository;
import com.aegisai.backend.repository.TenantRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class BudgetEnforcementIntegrationTest extends AbstractIntegrationTest {

    @PersistenceContext
    private EntityManager em;

    @Autowired private TenantRepository tenantRepo;
    @Autowired private DepartmentRepository departmentRepo;

    private Tenant tenant;

    @BeforeEach
    void setUp() {
        tenant = tenantRepo.save(Tenant.builder()
                .name("Budget Test " + UUID.randomUUID().toString().substring(0, 8))
                .domain("budget-" + UUID.randomUUID().toString().substring(0, 8) + ".example.com")
                .slug("budget-" + UUID.randomUUID().toString().substring(0, 8))
                .plan("ENTERPRISE").budgetLimit(new BigDecimal("50000")).build());
        em.flush();
    }

    @Test
    void atomicIncrement_shouldNeverLoseUpdates() throws Exception {
        Department dept = departmentRepo.save(Department.builder()
                .tenant(tenant).name("Concurrency Test")
                .budgetLimit(new BigDecimal("10000"))
                .currentSpend(BigDecimal.ZERO)
                .build());
        em.flush();

        int threadCount = 50;
        BigDecimal costPerRequest = new BigDecimal("1.00");
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    int updated = departmentRepo.incrementDepartmentSpend(
                            dept.getId(), tenant.getId(), costPerRequest);
                    if (updated > 0) {
                        successCount.incrementAndGet();
                    } else {
                        failCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    failCount.incrementAndGet();
                }
            });
        }

        startLatch.countDown();
        executor.shutdown();
        executor.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS);

        em.clear();
        Department updated = departmentRepo.findById(dept.getId()).orElseThrow();
        BigDecimal expectedSpend = costPerRequest.multiply(BigDecimal.valueOf(successCount.get()));

        assertThat(updated.getCurrentSpend())
                .as("All %d successful increments should be reflected", successCount.get())
                .isEqualByComparingTo(expectedSpend);

        assertThat(updated.getCurrentSpend().intValue())
                .isEqualTo(successCount.get());
    }

    @Test
    void atomicIncrement_singleRequest_shouldUpdateSpend() {
        Department dept = departmentRepo.save(Department.builder()
                .tenant(tenant).name("Single Request Test")
                .budgetLimit(new BigDecimal("1000"))
                .currentSpend(BigDecimal.ZERO)
                .build());
        em.flush();

        int updated = departmentRepo.incrementDepartmentSpend(
                dept.getId(), tenant.getId(), new BigDecimal("0.0500"));

        assertThat(updated).isEqualTo(1);

        em.clear();
        Department reloaded = departmentRepo.findById(dept.getId()).orElseThrow();
        assertThat(reloaded.getCurrentSpend()).isEqualByComparingTo(new BigDecimal("0.0500"));
    }

    @Test
    void resetAllDepartmentSpend_shouldZeroAllDepartments() {
        Department dept1 = departmentRepo.save(Department.builder()
                .tenant(tenant).name("Dept 1")
                .budgetLimit(new BigDecimal("1000"))
                .currentSpend(new BigDecimal("500"))
                .build());
        Department dept2 = departmentRepo.save(Department.builder()
                .tenant(tenant).name("Dept 2")
                .budgetLimit(new BigDecimal("2000"))
                .currentSpend(new BigDecimal("1200"))
                .build());
        em.flush();

        int resetCount = departmentRepo.resetAllDepartmentSpend(tenant.getId());
        assertThat(resetCount).isEqualTo(2);

        em.clear();
        Department r1 = departmentRepo.findById(dept1.getId()).orElseThrow();
        Department r2 = departmentRepo.findById(dept2.getId()).orElseThrow();
        assertThat(r1.getCurrentSpend()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(r2.getCurrentSpend()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void departmentBudgetLimit_boundaryConditions() {
        Department dept = departmentRepo.save(Department.builder()
                .tenant(tenant).name("Boundary Test")
                .budgetLimit(new BigDecimal("100"))
                .currentSpend(new BigDecimal("99.99"))
                .build());
        em.flush();

        departmentRepo.incrementDepartmentSpend(dept.getId(), tenant.getId(), new BigDecimal("0.01"));

        em.clear();
        Department reloaded = departmentRepo.findById(dept.getId()).orElseThrow();
        assertThat(reloaded.getCurrentSpend()).isEqualByComparingTo(new BigDecimal("100.00"));

        departmentRepo.incrementDepartmentSpend(dept.getId(), tenant.getId(), new BigDecimal("0.01"));

        em.clear();
        reloaded = departmentRepo.findById(dept.getId()).orElseThrow();
        assertThat(reloaded.getCurrentSpend()).isEqualByComparingTo(new BigDecimal("100.01"));
    }

    @Test
    void departmentWithZeroBudget_shouldAllowAllRequests() {
        Department dept = departmentRepo.save(Department.builder()
                .tenant(tenant).name("Zero Budget")
                .budgetLimit(BigDecimal.ZERO)
                .currentSpend(BigDecimal.ZERO)
                .build());
        em.flush();

        departmentRepo.incrementDepartmentSpend(dept.getId(), tenant.getId(), new BigDecimal("100.00"));

        em.clear();
        Department reloaded = departmentRepo.findById(dept.getId()).orElseThrow();
        assertThat(reloaded.getCurrentSpend()).isEqualByComparingTo(new BigDecimal("100.00"));
    }
}
