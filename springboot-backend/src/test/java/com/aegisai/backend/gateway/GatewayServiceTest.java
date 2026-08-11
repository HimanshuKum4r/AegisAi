package com.aegisai.backend.gateway;

import com.aegisai.backend.domain.entity.Department;
import com.aegisai.backend.domain.entity.Policy;
import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.PolicyCategory;
import com.aegisai.backend.domain.enums.PolicySeverity;
import com.aegisai.backend.exception.LlmProviderException;
import com.aegisai.backend.exception.RateLimitExceededException;
import com.aegisai.backend.gateway.model.GatewayRequest;
import com.aegisai.backend.gateway.model.GatewayResponse;
import com.aegisai.backend.gateway.scanner.PromptScannerPipeline;
import com.aegisai.backend.repository.*;
import com.aegisai.backend.service.GatewayService;
import com.aegisai.backend.service.KafkaProducerService;
import com.aegisai.backend.service.PricingService;
import com.aegisai.backend.service.RateLimitingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GatewayServiceTest {

    @Mock private LlmRouter llmRouter;
    @Mock private PromptScannerPipeline scannerPipeline;
    @Mock private PolicyRepository policyRepository;
    @Mock private TelemetryLogRepository telemetryLogRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private BudgetAlertRepository budgetAlertRepository;
    @Mock private AuditLogRepository auditLogRepository;
    @Mock private KafkaProducerService kafkaProducerService;
    @Mock private RateLimitingService rateLimitingService;
    @Mock private PricingService pricingService;

    private GatewayService gatewayService;

    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID API_KEY_ID = UUID.randomUUID();
    private static final UUID DEPARTMENT_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        gatewayService = new GatewayService(
                llmRouter, scannerPipeline, policyRepository,
                telemetryLogRepository, departmentRepository,
                budgetAlertRepository, auditLogRepository,
                kafkaProducerService, rateLimitingService, pricingService);
        ReflectionTestUtils.setField(gatewayService, "alertThresholdsConfig", "50,80,95,100");
        ReflectionTestUtils.setField(gatewayService, "estimatedCostMultiplier", 2.0);
    }

    private GatewayRequest buildRequest(String message) {
        return GatewayRequest.builder()
                .tenantId(TENANT_ID)
                .userId(USER_ID)
                .apiKeyId(API_KEY_ID)
                .departmentId(DEPARTMENT_ID)
                .provider("ollama")
                .model("llama3")
                .userMessage(message)
                .temperature(0.7)
                .maxTokens(1000)
                .build();
    }

    private PromptScannerPipeline.PipelineResult cleanResult() {
        return new PromptScannerPipeline.PipelineResult(
                "clean", PolicyAction.ALLOW, PolicySeverity.LOW, 0.0,
                List.of(), List.of(), false, false, false);
    }

    private GatewayResponse providerResponse(String text) {
        return GatewayResponse.builder()
                .responseText(text)
                .model("llama3")
                .provider("ollama")
                .finishReason("stop")
                .promptTokens(10)
                .completionTokens(20)
                .totalTokens(30)
                .costUsd(new BigDecimal("0.001"))
                .latencyMs(150)
                .build();
    }

    private void stubHappyPath(String userMessage, String responseText) {
        when(policyRepository.findActivePoliciesByTenantId(TENANT_ID)).thenReturn(List.of());
        when(departmentRepository.findByIdAndTenantId(DEPARTMENT_ID, TENANT_ID))
                .thenReturn(Optional.of(Department.builder()
                        .id(DEPARTMENT_ID)
                        .budgetLimit(BigDecimal.valueOf(1000))
                        .currentSpend(BigDecimal.ZERO)
                        .build()));
        when(pricingService.estimateMaxCost(eq("ollama"), eq("llama3"), anyInt(), eq(1000)))
                .thenReturn(new BigDecimal("0.0001"));
        when(scannerPipeline.scan(eq(userMessage), any())).thenReturn(cleanResult());
        when(scannerPipeline.scan(eq(responseText), any())).thenReturn(cleanResult());
        when(llmRouter.route(any())).thenReturn(providerResponse(responseText));
        when(departmentRepository.incrementDepartmentSpend(eq(DEPARTMENT_ID), eq(TENANT_ID), any(BigDecimal.class)))
                .thenReturn(1);
    }

    // ===== Test 1: Request within rate limit =====
    @Test
    void processRequest_withinRateLimit_callsProviderAndReturns() {
        stubHappyPath("Hello", "Response from LLM");

        GatewayResponse response = gatewayService.processRequest(buildRequest("Hello"));

        assertThat(response.isBlocked()).isFalse();
        assertThat(response.getResponseText()).isEqualTo("Response from LLM");

        verify(rateLimitingService).checkApiKeyLimit(API_KEY_ID, 0);
        verify(rateLimitingService).checkUserLimit(USER_ID, 0);
        verify(rateLimitingService).checkTenantLimit(TENANT_ID);
        verify(llmRouter).route(any());
    }

    // ===== Test 2: Request exceeding rate limit =====
    @Test
    void processRequest_userRateLimitExceeded_throwsRateLimitException() {
        doThrow(new RateLimitExceededException(60))
                .when(rateLimitingService).checkUserLimit(USER_ID, 0);

        assertThatThrownBy(() -> gatewayService.processRequest(buildRequest("Hello")))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Rate limit exceeded");

        verify(llmRouter, never()).route(any());
        verify(scannerPipeline, never()).scan(any(), any());
    }

    @Test
    void processRequest_tenantRateLimitExceeded_throwsRateLimitException() {
        doThrow(new RateLimitExceededException(3600))
                .when(rateLimitingService).checkTenantLimit(TENANT_ID);

        assertThatThrownBy(() -> gatewayService.processRequest(buildRequest("Hello")))
                .isInstanceOf(RateLimitExceededException.class);

        verify(llmRouter, never()).route(any());
    }

    // ===== Test 3: Concurrent requests (verify atomic rate limiting is called) =====
    @Test
    void processRequest_multipleCallsEachEnforcesRateLimit() {
        stubHappyPath("First", "Response 1");
        when(llmRouter.route(any()))
                .thenReturn(providerResponse("Response 1"))
                .thenReturn(providerResponse("Response 2"));
        when(scannerPipeline.scan(eq("Second"), any())).thenReturn(cleanResult());
        when(scannerPipeline.scan(eq("Response 2"), any())).thenReturn(cleanResult());

        gatewayService.processRequest(buildRequest("First"));
        gatewayService.processRequest(buildRequest("Second"));

        verify(rateLimitingService, times(2)).checkUserLimit(USER_ID, 0);
        verify(rateLimitingService, times(2)).checkTenantLimit(TENANT_ID);
        verify(llmRouter, times(2)).route(any());
    }

    // ===== Test 4: Redis unavailable (fails CLOSED) =====
    @Test
    void processRequest_redisUnavailable_failsClosed_throwsRateLimitException() {
        doThrow(new RateLimitExceededException(60))
                .when(rateLimitingService).checkApiKeyLimit(API_KEY_ID, 0);

        assertThatThrownBy(() -> gatewayService.processRequest(buildRequest("Hello")))
                .isInstanceOf(RateLimitExceededException.class);

        verify(llmRouter, never()).route(any());
    }

    // ===== Test 5: Budget exceeded =====
    @Test
    void processRequest_budgetExhausted_blocksBeforeProvider() {
        when(policyRepository.findActivePoliciesByTenantId(TENANT_ID)).thenReturn(List.of());
        when(departmentRepository.findByIdAndTenantId(DEPARTMENT_ID, TENANT_ID))
                .thenReturn(Optional.of(Department.builder()
                        .id(DEPARTMENT_ID)
                        .budgetLimit(BigDecimal.valueOf(100))
                        .currentSpend(BigDecimal.valueOf(100))
                        .build()));
        when(pricingService.estimateMaxCost(eq("ollama"), eq("llama3"), anyInt(), eq(1000)))
                .thenReturn(new BigDecimal("0.001"));

        GatewayResponse response = gatewayService.processRequest(buildRequest("Hello"));

        assertThat(response.isBlocked()).isTrue();
        assertThat(response.getBlockReason()).isEqualTo("BUDGET_EXCEEDED");

        verify(llmRouter, never()).route(any());
    }

    @Test
    void processRequest_budgetExhausted_telemetryStillLogged() {
        when(policyRepository.findActivePoliciesByTenantId(TENANT_ID)).thenReturn(List.of());
        when(departmentRepository.findByIdAndTenantId(DEPARTMENT_ID, TENANT_ID))
                .thenReturn(Optional.of(Department.builder()
                        .id(DEPARTMENT_ID)
                        .budgetLimit(BigDecimal.valueOf(100))
                        .currentSpend(BigDecimal.valueOf(100))
                        .build()));
        when(pricingService.estimateMaxCost(eq("ollama"), eq("llama3"), anyInt(), eq(1000)))
                .thenReturn(new BigDecimal("0.001"));

        gatewayService.processRequest(buildRequest("Hello"));

        verify(telemetryLogRepository).save(any());
    }

    // ===== Test 6: Scanner BLOCK =====
    @Test
    void processRequest_scannerBlocks_requestNeverReachesProvider() {
        when(policyRepository.findActivePoliciesByTenantId(TENANT_ID)).thenReturn(List.of());
        when(departmentRepository.findByIdAndTenantId(DEPARTMENT_ID, TENANT_ID))
                .thenReturn(Optional.of(Department.builder()
                        .id(DEPARTMENT_ID)
                        .budgetLimit(BigDecimal.valueOf(1000))
                        .currentSpend(BigDecimal.ZERO)
                        .build()));
        when(pricingService.estimateMaxCost(eq("ollama"), eq("llama3"), anyInt(), eq(1000)))
                .thenReturn(new BigDecimal("0.001"));

        PromptScannerPipeline.PipelineResult blockedResult = new PromptScannerPipeline.PipelineResult(
                "malicious prompt", PolicyAction.BLOCK, PolicySeverity.CRITICAL, 0.95,
                List.of(), List.of("SECRET_SCAN:api_key_detected"), true, false, false);
        when(scannerPipeline.scan(eq("malicious prompt"), any())).thenReturn(blockedResult);

        GatewayResponse response = gatewayService.processRequest(buildRequest("malicious prompt"));

        assertThat(response.isBlocked()).isTrue();
        assertThat(response.getBlockReason()).isEqualTo("POLICY_VIOLATION");
        verify(llmRouter, never()).route(any());
    }

    // ===== Test 7: Scanner MASK =====
    @Test
    void processRequest_scannerMasks_promptIsRedactedBeforeProvider() {
        when(policyRepository.findActivePoliciesByTenantId(TENANT_ID)).thenReturn(List.of());
        when(departmentRepository.findByIdAndTenantId(DEPARTMENT_ID, TENANT_ID))
                .thenReturn(Optional.of(Department.builder()
                        .id(DEPARTMENT_ID)
                        .budgetLimit(BigDecimal.valueOf(1000))
                        .currentSpend(BigDecimal.ZERO)
                        .build()));
        when(pricingService.estimateMaxCost(eq("ollama"), eq("llama3"), anyInt(), eq(1000)))
                .thenReturn(new BigDecimal("0.001"));

        PromptScannerPipeline.PipelineResult maskedResult = new PromptScannerPipeline.PipelineResult(
                "My email is [REDACTED]", PolicyAction.MASK, PolicySeverity.HIGH, 0.85,
                List.of(), List.of("PII_SCAN:ssn_detected"), false, true, false);
        when(scannerPipeline.scan(eq("My SSN is 123-45-6789"), any())).thenReturn(maskedResult);

        GatewayResponse providerResp = providerResponse("Response after mask");
        when(llmRouter.route(any())).thenReturn(providerResp);
        when(scannerPipeline.scan(eq("Response after mask"), any())).thenReturn(cleanResult());
        when(departmentRepository.incrementDepartmentSpend(eq(DEPARTMENT_ID), eq(TENANT_ID), any(BigDecimal.class)))
                .thenReturn(1);

        GatewayResponse response = gatewayService.processRequest(buildRequest("My SSN is 123-45-6789"));

        assertThat(response.isBlocked()).isFalse();
        assertThat(response.getActionTaken()).isEqualTo(PolicyAction.MASK);

        ArgumentCaptor<GatewayRequest> captor = ArgumentCaptor.forClass(GatewayRequest.class);
        verify(llmRouter).route(captor.capture());
        assertThat(captor.getValue().getUserMessage()).isEqualTo("My email is [REDACTED]");
    }

    // ===== Test 8: Policy BLOCK (model blocklist) =====
    @Test
    void processRequest_modelBlockedByPolicy_blocksBeforeProvider() {
        Policy modelBlockPolicy = Policy.builder()
                .id(UUID.randomUUID())
                .isActive(true)
                .category(PolicyCategory.MODEL_BLOCKLIST)
                .rules(List.of(Map.of("model", "gpt-4")))
                .build();
        when(policyRepository.findActivePoliciesByTenantId(TENANT_ID)).thenReturn(List.of(modelBlockPolicy));
        when(departmentRepository.findByIdAndTenantId(DEPARTMENT_ID, TENANT_ID))
                .thenReturn(Optional.of(Department.builder()
                        .id(DEPARTMENT_ID)
                        .budgetLimit(BigDecimal.valueOf(1000))
                        .currentSpend(BigDecimal.ZERO)
                        .build()));
        when(pricingService.estimateMaxCost(eq("openai"), eq("gpt-4"), anyInt(), eq(1000)))
                .thenReturn(new BigDecimal("0.001"));

        PromptScannerPipeline.PipelineResult cleanInput = cleanResult();
        when(scannerPipeline.scan(eq("Hello"), any())).thenReturn(cleanInput);

        GatewayRequest request = GatewayRequest.builder()
                .tenantId(TENANT_ID).userId(USER_ID).apiKeyId(API_KEY_ID)
                .departmentId(DEPARTMENT_ID)
                .provider("openai").model("gpt-4").userMessage("Hello")
                .temperature(0.7).maxTokens(1000).build();

        GatewayResponse response = gatewayService.processRequest(request);

        assertThat(response.isBlocked()).isTrue();
        assertThat(response.getBlockReason()).isEqualTo("POLICY_VIOLATION");
        assertThat(response.getIssuesTriggered()).contains("POLICY_VIOLATION");
        assertThat(response.getBlockReason()).isNotEmpty();
        verify(llmRouter, never()).route(any());
    }

    // ===== Test 9: Successful provider call =====
    @Test
    void processRequest_successfulCall_recordsCostAndTelemetry() {
        stubHappyPath("Hello", "Response from LLM");

        GatewayResponse response = gatewayService.processRequest(buildRequest("Hello"));

        assertThat(response.isBlocked()).isFalse();
        assertThat(response.getResponseText()).isEqualTo("Response from LLM");
        assertThat(response.getPromptTokens()).isEqualTo(10);
        assertThat(response.getCompletionTokens()).isEqualTo(20);

        verify(telemetryLogRepository).save(any());
        verify(departmentRepository).incrementDepartmentSpend(eq(DEPARTMENT_ID), eq(TENANT_ID), any(BigDecimal.class));
    }

    // ===== Test 10: Provider failure =====
    @Test
    void processRequest_providerThrows_throwsLlmProviderException() {
        when(policyRepository.findActivePoliciesByTenantId(TENANT_ID)).thenReturn(List.of());
        when(departmentRepository.findByIdAndTenantId(DEPARTMENT_ID, TENANT_ID))
                .thenReturn(Optional.of(Department.builder()
                        .id(DEPARTMENT_ID)
                        .budgetLimit(BigDecimal.valueOf(1000))
                        .currentSpend(BigDecimal.ZERO)
                        .build()));
        when(pricingService.estimateMaxCost(eq("ollama"), eq("llama3"), anyInt(), eq(1000)))
                .thenReturn(new BigDecimal("0.001"));

        PromptScannerPipeline.PipelineResult cleanInput = cleanResult();
        when(scannerPipeline.scan(eq("Hello"), any())).thenReturn(cleanInput);

        when(llmRouter.route(any())).thenThrow(new LlmProviderException("ollama", "Connection refused"));

        assertThatThrownBy(() -> gatewayService.processRequest(buildRequest("Hello")))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("ollama");

        verify(telemetryLogRepository, never()).save(any());
    }

    // ===== Validation tests =====
    @Test
    void processRequest_noMessageAndNoMessages_throwsIllegalArgument() {
        GatewayRequest emptyRequest = GatewayRequest.builder()
                .tenantId(TENANT_ID).userId(USER_ID)
                .provider("ollama").model("llama3")
                .build();

        assertThatThrownBy(() -> gatewayService.processRequest(emptyRequest))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("user message or a messages array");

        verify(llmRouter, never()).route(any());
    }

    @Test
    void processRequest_missingProvider_throwsIllegalArgument() {
        GatewayRequest noProvider = GatewayRequest.builder()
                .tenantId(TENANT_ID).userId(USER_ID)
                .model("llama3").userMessage("Hello")
                .build();

        assertThatThrownBy(() -> gatewayService.processRequest(noProvider))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Provider is required");
    }

    @Test
    void processRequest_missingModel_throwsIllegalArgument() {
        GatewayRequest noModel = GatewayRequest.builder()
                .tenantId(TENANT_ID).userId(USER_ID)
                .provider("ollama").userMessage("Hello")
                .build();

        assertThatThrownBy(() -> gatewayService.processRequest(noModel))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Model is required");
    }

    // ===== Output scanner BLOCK test =====
    @Test
    void processRequest_outputBlocked_blocksAfterProviderCall() {
        when(policyRepository.findActivePoliciesByTenantId(TENANT_ID)).thenReturn(List.of());
        when(departmentRepository.findByIdAndTenantId(DEPARTMENT_ID, TENANT_ID))
                .thenReturn(Optional.of(Department.builder()
                        .id(DEPARTMENT_ID)
                        .budgetLimit(BigDecimal.valueOf(1000))
                        .currentSpend(BigDecimal.ZERO)
                        .build()));
        when(pricingService.estimateMaxCost(eq("ollama"), eq("llama3"), anyInt(), eq(1000)))
                .thenReturn(new BigDecimal("0.001"));

        when(scannerPipeline.scan(eq("Hello"), any())).thenReturn(cleanResult());

        GatewayResponse providerResponse = providerResponse("Here is a secret: sk_live_12345");
        when(llmRouter.route(any())).thenReturn(providerResponse);

        PromptScannerPipeline.PipelineResult outputBlocked = new PromptScannerPipeline.PipelineResult(
                "Here is a secret: sk_live_12345", PolicyAction.BLOCK, PolicySeverity.CRITICAL, 0.99,
                List.of(), List.of("SECRET_SCAN:api_key_in_response"), true, false, false);
        when(scannerPipeline.scan(eq("Here is a secret: sk_live_12345"), any())).thenReturn(outputBlocked);
        when(departmentRepository.incrementDepartmentSpend(eq(DEPARTMENT_ID), eq(TENANT_ID), any(BigDecimal.class)))
                .thenReturn(1);

        GatewayResponse response = gatewayService.processRequest(buildRequest("Hello"));

        assertThat(response.isBlocked()).isTrue();
        assertThat(response.getBlockReason()).isEqualTo("RESPONSE_VIOLATION");

        // Verify that the department is still charged even though the response was blocked
        verify(departmentRepository).incrementDepartmentSpend(eq(DEPARTMENT_ID), eq(TENANT_ID), any(BigDecimal.class));
    }
}
