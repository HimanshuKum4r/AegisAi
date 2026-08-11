package com.aegisai.backend.service;

import com.aegisai.backend.domain.entity.*;
import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.BudgetAlertStatus;
import com.aegisai.backend.event.GatewayRequestEvent;
import com.aegisai.backend.event.SecurityViolationEvent;
import com.aegisai.backend.exception.RateLimitExceededException;
import com.aegisai.backend.gateway.LlmRouter;
import com.aegisai.backend.gateway.model.GatewayRequest;
import com.aegisai.backend.gateway.model.GatewayResponse;
import com.aegisai.backend.gateway.scanner.PromptScannerPipeline;
import com.aegisai.backend.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class GatewayService {

    private final LlmRouter llmRouter;
    private final PromptScannerPipeline scannerPipeline;
    private final PolicyRepository policyRepository;
    private final TelemetryLogRepository telemetryLogRepository;
    private final DepartmentRepository departmentRepository;
    private final BudgetAlertRepository budgetAlertRepository;
    private final AuditLogRepository auditLogRepository;
    private final KafkaProducerService kafkaProducerService;
    private final RateLimitingService rateLimitingService;
    private final PricingService pricingService;

    @Value("${aegis.budget.alert-thresholds:50,80,95,100}")
    private String alertThresholdsConfig;

    @Value("${aegis.budget.estimated-cost-multiplier:2.0}")
    private double estimatedCostMultiplier;

    private int[] getAlertThresholds() {
        return Arrays.stream(alertThresholdsConfig.split(","))
                .mapToInt(Integer::parseInt)
                .toArray();
    }

    /**
     * Process a non-streaming gateway request.
     *
     * Pipeline (safe execution order):
     * 0. Rate limit check (atomic Redis — fails CLOSED on Redis error)
     * 1. Request validation (reject early if no content to process)
     * 2. Load tenant policies (READ transaction)
     * 3. Pre-flight budget check + estimated cost check (blocks BEFORE LLM call)
     * 4. Scan prompt (in-memory, no transaction)
     * 5. If blocked → log + return block response (LLM never called)
     * 6. Forward to LLM provider (NO transaction — external HTTP call)
     * 7. Scan response for output violations (in-memory)
     * 8. Build final response (merge input + output scan results)
     * 9. Persist telemetry + update budget atomically (single transaction)
     * 10. Budget alerts are checked after spend increment, within same transaction
     */
    @PreAuthorize("hasPermission(null, 'GATEWAY_ACCESS')")
    public GatewayResponse processRequest(GatewayRequest request) {
        UUID tenantId = request.getTenantId();
        UUID userId = request.getUserId();
        UUID apiKeyId = request.getApiKeyId();
        UUID departmentId = request.getDepartmentId();

        // 0. Rate limiting — atomic Redis check, fails CLOSED on Redis error
        enforceRateLimits(userId, tenantId, apiKeyId);

        // 1. Request validation — reject early if no content to process
        validateRequest(request);

        // 2. Load active policies (read-only transaction)
        List<Policy> activePolicies = loadActivePolicies(tenantId);

        // 3. Budget pre-flight check — blocks BEFORE LLM call
        //    Includes estimated cost check to reject requests that cannot be afforded
        if (departmentId != null) {
            BigDecimal estimatedCost = estimateRequestCost(request);
            boolean budgetExhausted = checkBudgetExhausted(departmentId, tenantId, estimatedCost);
            if (budgetExhausted) {
                logTelemetry(request, null, null, 0);
                return buildBlockResponse("BUDGET_EXCEEDED",
                        "Department budget has been exhausted or cannot afford this request. Contact your administrator.",
                        request);
            }
        }

        // 4. Scan the prompt (in-memory, no DB transaction needed)
        PromptScannerPipeline.PipelineResult scanResult =
                scannerPipeline.scan(request.getUserMessage() != null ? request.getUserMessage() : "", activePolicies);

        // Also check model blocklist
        if (isModelBlocked(request.getModel(), activePolicies)) {
            scanResult = new PromptScannerPipeline.PipelineResult(
                    scanResult.processedText(),
                    PolicyAction.BLOCK,
                    com.aegisai.backend.domain.enums.PolicySeverity.CRITICAL,
                    1.0,
                    scanResult.scanResults(),
                    new ArrayList<>(scanResult.allIssues()) {{ add("MODEL_BLOCKLIST:" + request.getModel()); }},
                    scanResult.hasSecrets(),
                    scanResult.hasPii(),
                    scanResult.hasInjection()
            );
        }

        // 5. If blocked by scanner — LLM never called
        if (scanResult.finalAction() == PolicyAction.BLOCK) {
            logTelemetry(request, null, scanResult, 0);
            return buildBlockResponse("POLICY_VIOLATION",
                    "Request blocked by security policy: " + scanResult.allIssues(),
                    request);
        }

        // 6. Build the (potentially redacted) request to forward
        GatewayRequest forwardRequest = GatewayRequest.builder()
                .tenantId(request.getTenantId())
                .userId(request.getUserId())
                .departmentId(request.getDepartmentId())
                .apiKeyId(request.getApiKeyId())
                .correlationId(request.getCorrelationId())
                .provider(request.getProvider())
                .model(request.getModel())
                .systemPrompt(request.getSystemPrompt())
                .userMessage(scanResult.processedText())
                .messages(request.getMessages())
                .temperature(request.getTemperature())
                .maxTokens(request.getMaxTokens())
                .stream(false)
                .build();

        // 7. Forward to LLM provider (REAL HTTP call — NO transaction held)
        GatewayResponse llmResponse = llmRouter.route(forwardRequest);

        // 8. Scan the response for output violations (in-memory)
        PromptScannerPipeline.PipelineResult responseCheck =
                scannerPipeline.scan(llmResponse.getResponseText(), activePolicies);

        if (responseCheck.finalAction() == PolicyAction.BLOCK) {
            log.warn("LLM response blocked by output scanner for tenant {}", tenantId);

            // IMPORTANT: Even though the response is blocked, the LLM was called and
            // tokens were consumed. We still charge for the actual usage so departments
            // cannot consume LLM resources for free by triggering output violations.
            persistTelemetryAndSpend(request, llmResponse, scanResult, responseCheck, true);

            return buildBlockResponse("RESPONSE_VIOLATION",
                    "AI response blocked due to policy violation in output content.", request);
        }

        // 9. Build final response
        String finalResponseText = responseCheck.finalAction() == PolicyAction.MASK
                ? responseCheck.processedText()
                : llmResponse.getResponseText();

        List<String> allIssues = new ArrayList<>(scanResult.allIssues());
        allIssues.addAll(responseCheck.allIssues());

        PolicyAction finalAction = scanResult.finalAction() == PolicyAction.MASK
                || responseCheck.finalAction() == PolicyAction.MASK
                ? PolicyAction.MASK : PolicyAction.ALLOW;

        GatewayResponse finalResponse = GatewayResponse.builder()
                .responseText(finalResponseText)
                .model(llmResponse.getModel())
                .provider(llmResponse.getProvider())
                .finishReason(llmResponse.getFinishReason())
                .promptTokens(llmResponse.getPromptTokens())
                .completionTokens(llmResponse.getCompletionTokens())
                .totalTokens(llmResponse.getTotalTokens())
                .costUsd(llmResponse.getCostUsd())
                .latencyMs(llmResponse.getLatencyMs())
                .actionTaken(finalAction)
                .issuesTriggered(allIssues)
                .blocked(false)
                .build();

        // 10. Persist telemetry and update budget atomically (single transaction)
        persistTelemetryAndSpend(request, finalResponse, scanResult, responseCheck, false);

        return finalResponse;
    }

    /**
     * Process a streaming gateway request.
     * Returns a Flux of text chunks for SSE delivery to the client.
     *
     * NOTE: Streaming requests currently perform pre-flight budget checks
     * and policy scanning, but telemetry/budget tracking for streaming
     * responses is handled at a higher level (post-completion).
     * This is documented as a known limitation for future enhancement.
     */
    @PreAuthorize("hasPermission(null, 'GATEWAY_ACCESS')")
    public Flux<String> processStreamRequest(GatewayRequest request) {
        UUID tenantId = request.getTenantId();
        UUID userId = request.getUserId();
        UUID apiKeyId = request.getApiKeyId();

        // Rate limiting — same as non-streaming path
        enforceRateLimits(userId, tenantId, apiKeyId);

        // Validate request
        validateRequest(request);

        List<Policy> activePolicies = loadActivePolicies(tenantId);

        // Pre-flight budget check for streaming requests too
        UUID departmentId = request.getDepartmentId();
        if (departmentId != null) {
            BigDecimal estimatedCost = estimateRequestCost(request);
            boolean budgetExhausted = checkBudgetExhausted(departmentId, tenantId, estimatedCost);
            if (budgetExhausted) {
                return Flux.error(new IllegalStateException(
                        "Department budget has been exhausted or cannot afford this request."));
            }
        }

        // Scan prompt before streaming
        PromptScannerPipeline.PipelineResult scanResult =
                scannerPipeline.scan(request.getUserMessage() != null ? request.getUserMessage() : "", activePolicies);

        if (scanResult.finalAction() == PolicyAction.BLOCK) {
            return Flux.error(new SecurityException("Request blocked: " + scanResult.allIssues()));
        }

        GatewayRequest forwardRequest = GatewayRequest.builder()
                .tenantId(request.getTenantId())
                .userId(request.getUserId())
                .departmentId(request.getDepartmentId())
                .provider(request.getProvider())
                .model(request.getModel())
                .systemPrompt(request.getSystemPrompt())
                .userMessage(scanResult.processedText())
                .messages(request.getMessages())
                .temperature(request.getTemperature())
                .maxTokens(request.getMaxTokens())
                .stream(true)
                .build();

        return llmRouter.routeStream(forwardRequest);
    }

    // ===== Private helpers =====

    /**
     * Estimate the worst-case cost of a request before it is sent to the LLM.
     * Uses the configured maxTokens as estimated completion tokens.
     * Prompt token estimation uses a conservative 4 chars/token ratio.
     */
    private BigDecimal estimateRequestCost(GatewayRequest request) {
        int estimatedPromptTokens = estimatePromptTokens(request);
        int maxTokens = request.getMaxTokens() != null ? request.getMaxTokens() : 4096;
        return pricingService.estimateMaxCost(
                request.getProvider(), request.getModel(),
                estimatedPromptTokens, maxTokens);
    }

    /**
     * Conservative estimate of prompt tokens from the request content.
     * Uses 4 characters per token as a baseline (slightly generous for GPT-style tokenizers).
     */
    private int estimatePromptTokens(GatewayRequest request) {
        int chars = 0;
        if (request.getUserMessage() != null) {
            chars += request.getUserMessage().length();
        }
        if (request.getSystemPrompt() != null) {
            chars += request.getSystemPrompt().length();
        }
        if (request.getMessages() != null) {
            for (GatewayRequest.Message msg : request.getMessages()) {
                if (msg.getContent() != null) {
                    chars += msg.getContent().length();
                }
            }
        }
        // 4 chars/token + 10% overhead for tokenization, minimum 1 token
        return Math.max(1, (int) (chars / 4.0 * 1.1));
    }

    /**
     * Enforce rate limits using atomic Redis Lua scripts.
     * Hierarchy: API key → User → Tenant.
     * All levels are checked; the first exceeded limit rejects the request.
     * Fails CLOSED on Redis error — rejects request to prevent abuse.
     */
    private void enforceRateLimits(UUID userId, UUID tenantId, UUID apiKeyId) {
        if (apiKeyId != null) {
            rateLimitingService.checkApiKeyLimit(apiKeyId, 0);
        }
        if (userId != null) {
            rateLimitingService.checkUserLimit(userId, 0);
        }
        rateLimitingService.checkTenantLimit(tenantId);
    }

    /**
     * Validate the gateway request has the minimum required fields.
     * Rejects early before any expensive work (DB, scanning, LLM).
     */
    private void validateRequest(GatewayRequest request) {
        boolean hasUserMessage = request.getUserMessage() != null && !request.getUserMessage().isBlank();
        boolean hasMessages = request.getMessages() != null && !request.getMessages().isEmpty();

        if (!hasUserMessage && !hasMessages) {
            throw new IllegalArgumentException("Request must contain either a user message or a messages array");
        }
        if (request.getProvider() == null || request.getProvider().isBlank()) {
            throw new IllegalArgumentException("Provider is required");
        }
        if (request.getModel() == null || request.getModel().isBlank()) {
            throw new IllegalArgumentException("Model is required");
        }
    }

    @Transactional(readOnly = true)
    protected List<Policy> loadActivePolicies(UUID tenantId) {
        return policyRepository.findActivePoliciesByTenantId(tenantId);
    }

    /**
     * Check if the department budget is exhausted, considering both current spend
     * and the estimated cost of the incoming request.
     *
     * The department is blocked if:
     * - budgetLimit is set (> 0) AND
     * - currentSpend + estimatedCost >= budgetLimit
     *
     * This prevents requests that would exceed the budget, while allowing
     * requests that are within budget even if currentSpend is close to the limit.
     */
    @Transactional(readOnly = true)
    protected boolean checkBudgetExhausted(UUID departmentId, UUID tenantId, BigDecimal estimatedCost) {
        return departmentRepository.findByIdAndTenantId(departmentId, tenantId)
                .map(dept -> {
                    if (dept.getBudgetLimit().compareTo(BigDecimal.ZERO) <= 0) {
                        return false; // No budget limit set — always allow
                    }
                    // Block if current spend already at or over limit
                    if (dept.getCurrentSpend().compareTo(dept.getBudgetLimit()) >= 0) {
                        return true;
                    }
                    // Block if this request would push spend over the limit
                    if (estimatedCost != null && estimatedCost.compareTo(BigDecimal.ZERO) > 0) {
                        return dept.getCurrentSpend().add(estimatedCost)
                                .compareTo(dept.getBudgetLimit()) > 0;
                    }
                    return false;
                })
                .orElse(true); // Department not found — block
    }

    private boolean isModelBlocked(String model, List<Policy> policies) {
        return policies.stream()
                .filter(p -> p.isActive() &&
                        p.getCategory() == com.aegisai.backend.domain.enums.PolicyCategory.MODEL_BLOCKLIST)
                .flatMap(p -> p.getRules().stream())
                .anyMatch(rule -> {
                    Object modelValue = rule.get("model");
                    return modelValue != null &&
                            model.toLowerCase().contains(modelValue.toString().toLowerCase());
                });
    }

    private GatewayResponse buildBlockResponse(String reason, String message, GatewayRequest request) {
        return GatewayResponse.builder()
                .blocked(true)
                .blockReason(reason)
                .responseText(message)
                .provider(request.getProvider())
                .model(request.getModel())
                .costUsd(BigDecimal.ZERO)
                .latencyMs(0)
                .actionTaken(PolicyAction.BLOCK)
                .issuesTriggered(List.of(reason))
                .build();
    }

    /**
     * Atomically persist telemetry log AND update department spend in a single
     * transaction. This ensures consistency: if telemetry is saved, spend is
     * also updated; if either fails, both roll back.
     *
     * Budget alerts are checked after the spend increment. Alert creation
     * exceptions are caught separately to prevent them from rolling back
     * the spend increment.
     */
    @Transactional
    protected void persistTelemetryAndSpend(GatewayRequest request, GatewayResponse response,
            PromptScannerPipeline.PipelineResult inputScan,
            PromptScannerPipeline.PipelineResult outputScan,
            boolean isOutputBlocked) {

        UUID departmentId = request.getDepartmentId();
        UUID tenantId = request.getTenantId();
        BigDecimal cost = response.getCostUsd();

        // 1. Save telemetry log
        logTelemetry(request, response, inputScan, outputScan, response.getLatencyMs(), isOutputBlocked);

        // 2. Atomically increment department spend
        if (departmentId != null && cost != null && cost.compareTo(BigDecimal.ZERO) > 0) {
            int updated = departmentRepository.incrementDepartmentSpend(departmentId, tenantId, cost);
            if (updated == 0) {
                log.warn("Department spend update failed — department not found: {}", departmentId);
            } else {
                // 3. Check budget alerts (safe — caught exceptions won't roll back spend)
                checkAndCreateAlerts(departmentId, tenantId);
            }
        }
    }

    /**
     * Check budget thresholds and create alerts if any are newly crossed.
     * Exceptions from alert creation (e.g., unique constraint violations from
     * concurrent requests) are caught and logged to prevent them from rolling
     * back the spend increment transaction.
     */
    private void checkAndCreateAlerts(UUID departmentId, UUID tenantId) {
        try {
            departmentRepository.findByIdAndTenantId(departmentId, tenantId).ifPresent(dept -> {
                if (dept.getBudgetLimit().compareTo(BigDecimal.ZERO) > 0) {
                    double pct = dept.getCurrentSpend().doubleValue() / dept.getBudgetLimit().doubleValue() * 100;
                    for (int threshold : getAlertThresholds()) {
                        if (pct >= threshold) {
                            boolean alreadyExists = budgetAlertRepository
                                    .existsByDepartment_IdAndThresholdAndStatus(
                                            departmentId, threshold, BudgetAlertStatus.ACTIVE);
                            if (!alreadyExists) {
                                try {
                                    budgetAlertRepository.save(BudgetAlert.builder()
                                            .tenant(dept.getTenant())
                                            .department(dept)
                                            .threshold(threshold)
                                            .message(String.format("Department '%s' has reached %d%% of its budget (%.4f / %.4f)",
                                                    dept.getName(), threshold, dept.getCurrentSpend(), dept.getBudgetLimit()))
                                            .currentSpend(dept.getCurrentSpend())
                                            .budgetLimit(dept.getBudgetLimit())
                                            .build());
                                    log.warn("Budget alert triggered: dept={} threshold={}%", dept.getName(), threshold);
                                } catch (DataIntegrityViolationException e) {
                                    // Unique constraint violation from concurrent request — safe to ignore
                                    log.debug("Budget alert already exists for dept={} threshold={}", dept.getName(), threshold);
                                }
                            }
                        }
                    }
                }
            });
        } catch (Exception e) {
            log.error("Failed to check budget alerts: {}", e.getMessage());
        }
    }

    /**
     * Log telemetry to DB and publish to Kafka.
     * This is called within the same transaction as the spend update for consistency.
     */
    private void logTelemetry(GatewayRequest request, GatewayResponse response,
            PromptScannerPipeline.PipelineResult inputScan,
            PromptScannerPipeline.PipelineResult outputScan,
            long latencyMs, boolean isOutputBlocked) {
        try {
            List<Map<String, Object>> scanResultMaps = new ArrayList<>();

            // Merge input and output scan results
            PromptScannerPipeline.PipelineResult activeScan = inputScan;
            if (activeScan == null && outputScan != null) {
                activeScan = outputScan;
            }

            if (activeScan != null) {
                for (com.aegisai.backend.gateway.scanner.ScanResult sr : activeScan.scanResults()) {
                    Map<String, Object> srMap = new HashMap<>();
                    srMap.put("scanner", sr.getScannerName());
                    srMap.put("triggered", sr.isTriggered());
                    srMap.put("confidence", sr.getConfidence());
                    srMap.put("severity", sr.getSeverity() != null ? sr.getSeverity().name() : null);
                    srMap.put("action", sr.getAction() != null ? sr.getAction().name() : null);
                    srMap.put("matched", sr.getMatchedPatterns());
                    scanResultMaps.add(srMap);
                }
            }

            PolicyAction action = isOutputBlocked ? PolicyAction.BLOCK
                    : (activeScan != null && activeScan.finalAction() != null)
                            ? activeScan.finalAction() : PolicyAction.ALLOW;

            // Determine scan flags from both input and output
            boolean hasPii = (inputScan != null && inputScan.hasPii()) || (outputScan != null && outputScan.hasPii());
            boolean hasSecrets = (inputScan != null && inputScan.hasSecrets()) || (outputScan != null && outputScan.hasSecrets());
            boolean hasInjection = (inputScan != null && inputScan.hasInjection()) || (outputScan != null && outputScan.hasInjection());

            // Merge issues from both scans
            List<String> allIssues = new ArrayList<>();
            if (inputScan != null) allIssues.addAll(inputScan.allIssues());
            if (outputScan != null) allIssues.addAll(outputScan.allIssues());

            TelemetryLog logEntry = TelemetryLog.builder()
                    .tenantId(request.getTenantId())
                    .departmentId(request.getDepartmentId())
                    .userId(request.getUserId())
                    .apiKeyId(request.getApiKeyId())
                    .correlationId(request.getCorrelationId())
                    .provider(request.getProvider())
                    .model(request.getModel())
                    .promptTokens(response != null ? response.getPromptTokens() : 0)
                    .completionTokens(response != null ? response.getCompletionTokens() : 0)
                    .totalTokens(response != null ? response.getTotalTokens() : 0)
                    .costUsd(response != null ? response.getCostUsd() : BigDecimal.ZERO)
                    .latencyMs(latencyMs)
                    .actionTaken(action)
                    .hasPii(hasPii)
                    .hasSecrets(hasSecrets)
                    .hasInjection(hasInjection)
                    .scanResults(scanResultMaps)
                    .issuesTriggered(allIssues.toArray(new String[0]))
                    .build();

            telemetryLogRepository.save(logEntry);

            // Publish to Kafka for async downstream consumers (analytics, SIEM, etc.)
            kafkaProducerService.publishGatewayEvent(GatewayRequestEvent.builder()
                    .eventId(UUID.randomUUID())
                    .tenantId(request.getTenantId())
                    .userId(request.getUserId())
                    .apiKeyId(request.getApiKeyId())
                    .departmentId(request.getDepartmentId())
                    .provider(request.getProvider())
                    .model(request.getModel())
                    .correlationId(request.getCorrelationId())
                    .promptTokens(response != null ? response.getPromptTokens() : 0)
                    .completionTokens(response != null ? response.getCompletionTokens() : 0)
                    .totalTokens(response != null ? response.getTotalTokens() : 0)
                    .costUsd(response != null ? response.getCostUsd() : BigDecimal.ZERO)
                    .latencyMs(latencyMs)
                    .actionTaken(action)
                    .hasPii(hasPii)
                    .hasSecrets(hasSecrets)
                    .hasInjection(hasInjection)
                    .issuesTriggered(allIssues)
                    .blocked(action == PolicyAction.BLOCK)
                    .timestamp(Instant.now())
                    .build());

            // For security violations, publish a separate high-priority event
            if (!allIssues.isEmpty()) {
                kafkaProducerService.publishSecurityViolation(SecurityViolationEvent.builder()
                        .eventId(UUID.randomUUID())
                        .tenantId(request.getTenantId())
                        .userId(request.getUserId())
                        .apiKeyId(request.getApiKeyId())
                        .violationType(hasPii ? "PII" : hasSecrets ? "SECRET" :
                                hasInjection ? "INJECTION" : "TOXICITY")
                        .actionTaken(action.name())
                        .description(String.join(", ", allIssues))
                        .metadata(Map.of(
                                "issues", allIssues,
                                "model", request.getModel(),
                                "provider", request.getProvider()
                        ))
                        .timestamp(Instant.now())
                        .build());
            }

        } catch (Exception e) {
            log.error("Failed to log telemetry: {}", e.getMessage());
        }
    }

    /**
     * Legacy telemetry method for backward compatibility with tests.
     */
    private void logTelemetry(GatewayRequest request, GatewayResponse response,
            PromptScannerPipeline.PipelineResult scanResult, long latencyMs) {
        logTelemetry(request, response, scanResult, null, latencyMs, false);
    }
}
