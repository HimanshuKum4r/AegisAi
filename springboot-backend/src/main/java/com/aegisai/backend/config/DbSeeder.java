package com.aegisai.backend.config;

import com.aegisai.backend.model.*;
import com.aegisai.backend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;

@Component
public class DbSeeder {

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PolicyRepository policyRepository;

    @Autowired
    private TelemetryLogRepository telemetryLogRepository;

    @Autowired
    private BudgetAlertRepository budgetAlertRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @EventListener(ApplicationReadyEvent.class)
    public void seedDatabase() {
        if (tenantRepository.count() > 0) {
            return; // database contains values, bypass seeder
        }

        // 1. Create Workspace Tenant
        Tenant tenant = Tenant.builder()
                .id("tenant_acme")
                .name("Acme Enterprise")
                .domain("acme.com")
                .createdAt(LocalDateTime.now().minusDays(10))
                .build();
        tenantRepository.save(tenant);

        // 2. Create Departments
        Department eng = Department.builder()
                .id("dept_eng")
                .name("Core Engineering")
                .budgetLimit(1500.0)
                .tenant(tenant)
                .build();

        Department mktg = Department.builder()
                .id("dept_mktg")
                .name("Corporate Marketing")
                .budgetLimit(200.0)
                .tenant(tenant)
                .build();

        Department support = Department.builder()
                .id("dept_support")
                .name("Support & Operations")
                .budgetLimit(50.0)
                .tenant(tenant)
                .build();

        departmentRepository.saveAll(List.of(eng, mktg, support));

        // 3. Create Security Scanners policies
        Policy piiPolicy = Policy.builder()
                .id("pol_pii")
                .name("Personal Credit Masker")
                .type(PolicyType.PII_SCAN)
                .action(PolicyAction.MASK)
                .active(true)
                .rules(List.of("Credit Card", "Email", "Phone", "Aadhar", "PAN"))
                .tenant(tenant)
                .build();

        Policy secretsPolicy = Policy.builder()
                .id("pol_sec")
                .name("Corporate Credential Sanitizer")
                .type(PolicyType.SECRET_SCAN)
                .action(PolicyAction.MASK)
                .active(true)
                .rules(List.of("AWS Keys", "Stripe Keys", "OpenAI Token", "Github Token", "Private Keys"))
                .tenant(tenant)
                .build();

        Policy blocklistPolicy = Policy.builder()
                .id("pol_block")
                .name("Unapproved Models Block Gate")
                .type(PolicyType.MODEL_BLOCKLIST)
                .action(PolicyAction.BLOCK)
                .active(true)
                .rules(List.of("deepseek-r1", "llama-2"))
                .tenant(tenant)
                .build();

        policyRepository.saveAll(List.of(piiPolicy, secretsPolicy, blocklistPolicy));

        // 4. Create Demo Accounts
        User admin = User.builder()
                .id("u_admin")
                .email("admin@acme.com")
                .passwordHash(passwordEncoder.encode("admin123"))
                .role(UserRole.ADMIN)
                .tenant(tenant)
                .build();

        User auditor = User.builder()
                .id("u_auditor")
                .email("auditor@acme.com")
                .passwordHash(passwordEncoder.encode("auditor123"))
                .role(UserRole.SECURITY_AUDITOR)
                .tenant(tenant)
                .build();

        User finance = User.builder()
                .id("u_finance")
                .email("finance@acme.com")
                .passwordHash(passwordEncoder.encode("finance123"))
                .role(UserRole.FINANCE)
                .tenant(tenant)
                .build();

        User viewer = User.builder()
                .id("u_viewer")
                .email("viewer@acme.com")
                .passwordHash(passwordEncoder.encode("viewer123"))
                .role(UserRole.VIEWER)
                .tenant(tenant)
                .build();

        userRepository.saveAll(List.of(admin, auditor, finance, viewer));

        // 5. Build telemetry trend Logs
        LocalDateTime baseTime = LocalDateTime.now().minusDays(5);

        List<TelemetryLog> mockLogs = List.of(
                TelemetryLog.builder()
                        .id("log_0")
                        .tenantId("tenant_acme")
                        .userId("u_admin")
                        .userEmail("admin@acme.com")
                        .departmentId("dept_eng")
                        .departmentName("Core Engineering")
                        .provider("Google")
                        .model("gemini-1.5-pro")
                        .promptText("Help me scan our source repo for any credentials.")
                        .responseText("Checked source repo safely. No active keys exposed.")
                        .promptTokens(100)
                        .completionTokens(50)
                        .totalTokens(150)
                        .costUsd(0.003)
                        .latencyMs(320)
                        .hasPii(false)
                        .hasSecrets(false)
                        .actionTaken(PolicyAction.ALLOW)
                        .issuesTriggered(Collections.emptyList())
                        .timestamp(baseTime.plusHours(2))
                        .build(),

                TelemetryLog.builder()
                        .id("log_1")
                        .tenantId("tenant_acme")
                        .userId("u_auditor")
                        .userEmail("auditor@acme.com")
                        .departmentId("dept_eng")
                        .departmentName("Core Engineering")
                        .provider("OpenAI")
                        .model("gpt-4o")
                        .promptText("Review this login request with client email vinod@sample.com and credit card number 4111 2222 3333 4444.")
                        .responseText("Request validated securely. (Note: Outbound credentials/PII have been masked securely prior to tokenizing).")
                        .promptTokens(240)
                        .completionTokens(80)
                        .totalTokens(320)
                        .costUsd(0.0075)
                        .latencyMs(450)
                        .hasPii(true)
                        .hasSecrets(false)
                        .actionTaken(PolicyAction.MASK)
                        .issuesTriggered(List.of("PII:Email", "PII:Credit Card"))
                        .timestamp(baseTime.plusDays(1).plusHours(6))
                        .build(),

                TelemetryLog.builder()
                        .id("log_2")
                        .tenantId("tenant_acme")
                        .userId("u_finance")
                        .userEmail("finance@acme.com")
                        .departmentId("dept_mktg")
                        .departmentName("Corporate Marketing")
                        .provider("Anthropic")
                        .model("claude-3-sonnet")
                        .promptText("Draft promotional copies containing AWS credentials key AKIAIOSFODNN7INVALID.")
                        .responseText("Prompt blocked by system compliance policy filters.")
                        .promptTokens(0)
                        .completionTokens(0)
                        .totalTokens(0)
                        .costUsd(0.0)
                        .latencyMs(120)
                        .hasPii(false)
                        .hasSecrets(true)
                        .actionTaken(PolicyAction.BLOCK)
                        .issuesTriggered(List.of("SECRET:AWS Access Key"))
                        .timestamp(baseTime.plusDays(2).plusHours(12))
                        .build(),

                TelemetryLog.builder()
                        .id("log_3")
                        .tenantId("tenant_acme")
                        .userId("u_admin")
                        .userEmail("admin@acme.com")
                        .departmentId("dept_support")
                        .departmentName("Support & Operations")
                        .provider("Google")
                        .model("gemini-1.5-flash")
                        .promptText("Provide an automated checklist response for client queries.")
                        .responseText("Sure! Here is the standard client assistance onboarding checklist.")
                        .promptTokens(40)
                        .completionTokens(20)
                        .totalTokens(60)
                        .costUsd(0.00018)
                        .latencyMs(190)
                        .hasPii(false)
                        .hasSecrets(false)
                        .actionTaken(PolicyAction.ALLOW)
                        .issuesTriggered(Collections.emptyList())
                        .timestamp(LocalDateTime.now())
                        .build()
        );

        telemetryLogRepository.saveAll(mockLogs);
    }
}
