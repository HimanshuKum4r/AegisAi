package com.aegisai.backend.persistence;

import com.aegisai.backend.domain.entity.*;
import com.aegisai.backend.domain.enums.*;
import com.aegisai.backend.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class EnumPersistenceTest extends AbstractIntegrationTest {

    @PersistenceContext
    private EntityManager em;

    @Autowired private TenantRepository tenantRepo;
    @Autowired private PolicyRepository policyRepo;
    @Autowired private TelemetryLogRepository telemetryRepo;
    @Autowired private AuditLogRepository auditRepo;
    @Autowired private ApiKeyRepository apiKeyRepo;
    @Autowired private BudgetAlertRepository budgetAlertRepo;
    @Autowired private RoleRepository roleRepo;
    @Autowired private PermissionRepository permRepo;
    @Autowired private UserRepository userRepo;

    private Tenant tenant;
    private User user;

    @BeforeEach
    void setUp() {
        tenant = tenantRepo.save(Tenant.builder()
                .name("Test Corp").domain("test.example.com").slug("test")
                .plan("ENTERPRISE").budgetLimit(new BigDecimal("10000")).build());

        // Use a unique permission name per test to avoid collisions with V1 migration seed data
        String permName = "POLICY_READ_" + UUID.randomUUID().toString().substring(0, 8);
        Permission perm = permRepo.save(Permission.builder()
                .name(permName).description("Read policies").category("POLICY").build());

        Role role = roleRepo.save(Role.builder()
                .tenantId(tenant.getId()).name("Admin").isSystem(true)
                .permissions(Set.of(perm)).build());

        user = userRepo.save(User.builder()
                .tenant(tenant).email("admin@testcorp.example.com")
                .passwordHash("$2a$12$hashed").firstName("Admin").lastName("User")
                .roles(Set.of(role)).build());
    }

    @Test
    void policyEnumsShouldPersist() {
        Policy saved = policyRepo.save(Policy.builder()
                .tenant(tenant).name("Block PII")
                .category(PolicyCategory.PII_SCAN)
                .action(PolicyAction.BLOCK)
                .severity(PolicySeverity.CRITICAL)
                .confidenceThreshold(new BigDecimal("0.9000"))
                .priority(10).build());

        policyRepo.flush();
        em.clear();

        Policy loaded = policyRepo.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getCategory()).isEqualTo(PolicyCategory.PII_SCAN);
        assertThat(loaded.getAction()).isEqualTo(PolicyAction.BLOCK);
        assertThat(loaded.getSeverity()).isEqualTo(PolicySeverity.CRITICAL);
    }

    @Test
    void policyActionAllowShouldPersist() {
        Policy saved = policyRepo.save(Policy.builder()
                .tenant(tenant).name("Allow Audit")
                .category(PolicyCategory.KEYWORD_FILTER)
                .action(PolicyAction.ALLOW)
                .severity(PolicySeverity.LOW)
                .confidenceThreshold(new BigDecimal("0.5000"))
                .priority(50).build());

        policyRepo.flush();
        em.clear();

        Policy loaded = policyRepo.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getAction()).isEqualTo(PolicyAction.ALLOW);
        assertThat(loaded.getSeverity()).isEqualTo(PolicySeverity.LOW);
    }

    @Test
    void telemetryLogActionTakenShouldPersist() {
        TelemetryLog saved = telemetryRepo.save(TelemetryLog.builder()
                .tenantId(tenant.getId())
                .provider("openai").model("gpt-4")
                .promptTokens(100).completionTokens(50).totalTokens(150)
                .costUsd(new BigDecimal("0.0030"))
                .latencyMs(1200)
                .actionTaken(PolicyAction.BLOCK)
                .scanResults(java.util.List.of())
                .build());

        telemetryRepo.flush();
        em.clear();

        TelemetryLog loaded = telemetryRepo.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getActionTaken()).isEqualTo(PolicyAction.BLOCK);
    }

    @Test
    void auditLogEventTypeShouldPersist() {
        AuditLog saved = auditRepo.save(AuditLog.builder()
                .tenantId(tenant.getId())
                .eventType(AuditEventType.LOGIN)
                .resourceType("USER")
                .resourceId(UUID.randomUUID().toString())
                .action("LOGIN")
                .description("User logged in")
                .isSuccess(true)
                .build());

        auditRepo.flush();
        em.clear();

        AuditLog loaded = auditRepo.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getEventType()).isEqualTo(AuditEventType.LOGIN);
    }

    @Test
    void apiKeyStatusShouldPersist() {
        ApiKey saved = apiKeyRepo.save(ApiKey.builder()
                .tenant(tenant)
                .user(user)
                .name("Test Key")
                .keyPrefix("ak_test")
                .keyHash("hash123")
                .scopes(new String[]{"GATEWAY_ACCESS"})
                .status(ApiKeyStatus.ACTIVE)
                .rateLimitRpm(60)
                .build());

        apiKeyRepo.flush();
        em.clear();

        ApiKey loaded = apiKeyRepo.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(ApiKeyStatus.ACTIVE);
    }

    @Test
    void budgetAlertStatusShouldPersist() {
        BudgetAlert saved = budgetAlertRepo.save(BudgetAlert.builder()
                .tenant(tenant)
                .threshold(80)
                .message("Budget 80% reached")
                .currentSpend(new BigDecimal("800"))
                .budgetLimit(new BigDecimal("1000"))
                .status(BudgetAlertStatus.ACTIVE)
                .build());

        budgetAlertRepo.flush();
        em.clear();

        BudgetAlert loaded = budgetAlertRepo.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(BudgetAlertStatus.ACTIVE);
    }
}
