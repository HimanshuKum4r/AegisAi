package com.aegisai.backend.service;

import com.aegisai.backend.model.*;
import com.aegisai.backend.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class GatewayService {

    @Autowired
    private ScannerService scannerService;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private PolicyRepository policyRepository;

    @Autowired
    private TelemetryLogRepository telemetryLogRepository;

    @Autowired
    private BudgetAlertRepository budgetAlertRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    public static class GatewayResponse {
        public String status;
        public String responseText;
        public PolicyAction actionTaken;
        public List<String> issuesTriggered;
        public double costUsd;
        public double currentDepartmentSpend;
        public double departmentLimit;

        public GatewayResponse(String status, String responseText, PolicyAction actionTaken, List<String> issuesTriggered, double cost, double currentSpend, double budgetLimit) {
            this.status = status;
            this.responseText = responseText;
            this.actionTaken = actionTaken;
            this.issuesTriggered = issuesTriggered;
            this.costUsd = cost;
            this.currentDepartmentSpend = currentSpend;
            this.departmentLimit = budgetLimit;
        }
    }

    @Transactional
    public GatewayResponse handleChat(String userEmail, String tenantId, String departmentId, String provider, String model, String originalPrompt) {
        // 1. Fetch Tenant, User and Department
        Tenant tenant = tenantRepository.findById(tenantId).orElseThrow(() -> new RuntimeException("Tenant not found"));
        User user = userRepository.findByEmail(userEmail).orElseThrow(() -> new RuntimeException("User not found"));
        Department dept = departmentRepository.findById(departmentId).orElseThrow(() -> new RuntimeException("Department not found"));

        // 2. Fetch current active spend of this department
        List<TelemetryLog> logs = telemetryLogRepository.findByDepartmentId(departmentId);
        double currentSpend = logs.stream().mapToDouble(TelemetryLog::getCostUsd).sum();

        // 3. Check if department has already consumed 100% of budget Cap
        if (currentSpend >= dept.getBudgetLimit()) {
            List<String> issues = List.of("BUDGET_LIMIT_EXCEEDED");
            
            // Raise 100% block alert if not created
            triggerAlertIfNecessary(dept, currentSpend, 100, tenant);

            // Log blocking action
            logInterception(tenantId, user, dept, provider, model, originalPrompt, "[BLOCKED] Out of department SaaS budget cap", 0, 0, 0, 0, PolicyAction.BLOCK, issues);

            return new GatewayResponse(
                    "BLOCKED",
                    "Gateway Shield Intercepted: Your operational department budget cap (${" + dept.getBudgetLimit() + "}) has been fully consumed. Request blocked.",
                    PolicyAction.BLOCK,
                    issues,
                    0.0,
                    currentSpend,
                    dept.getBudgetLimit()
            );
        }

        // 4. Retrieve Active Policies and Scan prompt
        List<Policy> policies = policyRepository.findByTenantId(tenantId);
        ScannerService.ScanResult scan = scannerService.scanPrompt(originalPrompt, policies);

        // Check if model blocklist triggers
        boolean modelBlocked = policies.stream()
                .filter(p -> p.isActive() && p.getType() == PolicyType.MODEL_BLOCKLIST)
                .flatMap(p -> p.getRules().stream())
                .anyMatch(ruleModel -> model.toLowerCase().contains(ruleModel.toLowerCase()));

        if (modelBlocked) {
            scan.finalAction = PolicyAction.BLOCK;
            scan.issuesTriggered.add("MODEL_BLOCKLIST: " + model);
        }

        if (scan.finalAction == PolicyAction.BLOCK) {
            logInterception(tenantId, user, dept, provider, model, originalPrompt, "[REJECTED] Policy intercept validation failure", 0, 0, 0, 0, PolicyAction.BLOCK, scan.issuesTriggered);
            return new GatewayResponse(
                    "BLOCKED",
                    "Gateway Shield Intercepted: Outbound prompt was rejected by active compliance security policy filters: " + scan.issuesTriggered,
                    PolicyAction.BLOCK,
                    scan.issuesTriggered,
                    0.0,
                    currentSpend,
                    dept.getBudgetLimit()
            );
        }

        // 5. Simulate model prompt completion costs
        int promptTokens = originalPrompt.length() / 4 + 4;
        int completionTokens = 45;
        int totalTokens = promptTokens + completionTokens;
        
        // standard rates: $15.00 per million tokens input, $30.00/M output
        double estimatedCost = ((promptTokens * 15.0) + (completionTokens * 30.0)) / 1_000_000.0;
        long latencyMs = 250 + (long)(Math.random() * 800);

        String rawResponseText = "This is a secure AegisAI proxy verified response. Received your prompt successfully under compliance.";
        if (scan.finalAction == PolicyAction.MASK) {
            rawResponseText += "\n(Note: Outbound credentials/PII have been masked securely prior to tokenizing).";
        }

        double nextCumulativeSpend = currentSpend + estimatedCost;

        // 6. Write final sanitized log directly to table
        logInterception(tenantId, user, dept, provider, model, originalPrompt, rawResponseText, promptTokens, completionTokens, totalTokens, estimatedCost, scan.finalAction, scan.issuesTriggered);

        // 7. Verify warning thresholds
        double pct = (nextCumulativeSpend / dept.getBudgetLimit()) * 100.0;
        if (pct >= 100.0) {
            triggerAlertIfNecessary(dept, nextCumulativeSpend, 100, tenant);
        } else if (pct >= 80.0) {
            triggerAlertIfNecessary(dept, nextCumulativeSpend, 80, tenant);
        }

        return new GatewayResponse(
                "SUCCESS",
                rawResponseText,
                scan.finalAction,
                scan.issuesTriggered,
                estimatedCost,
                nextCumulativeSpend,
                dept.getBudgetLimit()
        );
    }

    private void logInterception(String tenantId, User user, Department dept, String provider, String model, String prompt, String rText, int pTok, int cTok, int tTok, double cost, PolicyAction action, List<String> issues) {
        TelemetryLog log = TelemetryLog.builder()
                .id("log_" + UUID.randomUUID().toString().substring(0, 8))
                .tenantId(tenantId)
                .userId(user.getId())
                .userEmail(user.getEmail())
                .departmentId(dept.getId())
                .departmentName(dept.getName())
                .provider(provider)
                .model(model)
                .promptText(prompt)
                .responseText(rText)
                .promptTokens(pTok)
                .completionTokens(cTok)
                .totalTokens(tTok)
                .costUsd(cost)
                .latencyMs(200 + (long)(Math.random() * 500))
                .hasPii(issues.stream().anyMatch(i -> i.startsWith("PII")))
                .hasSecrets(issues.stream().anyMatch(i -> i.startsWith("SECRET")))
                .actionTaken(action)
                .issuesTriggered(issues)
                .timestamp(LocalDateTime.now())
                .build();

        telemetryLogRepository.save(log);
    }

    private void triggerAlertIfNecessary(Department dept, double spend, int threshold, Tenant tenant) {
        boolean exists = budgetAlertRepository.existsByDepartmentIdAndThreshold(dept.getId(), threshold);
        if (!exists) {
            String msg = String.format("Department %s has spent $%.2f out of its $%.2f SaaS allocation cap, hitting the %d%% warning margin threshold.",
                    dept.getName(), spend, dept.getBudgetLimit(), threshold);

            BudgetAlert alert = BudgetAlert.builder()
                    .id("alert_" + UUID.randomUUID().toString().substring(0, 8))
                    .departmentId(dept.getId())
                    .departmentName(dept.getName())
                    .threshold(threshold)
                    .message(msg)
                    .currentSpend(spend)
                    .budgetLimit(dept.getBudgetLimit())
                    .createdAt(LocalDateTime.now())
                    .tenant(tenant)
                    .build();

            budgetAlertRepository.save(alert);
        }
    }
}
