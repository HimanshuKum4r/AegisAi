package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.dto.gateway.GatewayRequestDto;
import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.gateway.model.GatewayRequest;
import com.aegisai.backend.gateway.model.GatewayResponse;
import com.aegisai.backend.service.GatewayService;
import com.aegisai.backend.service.KafkaProducerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

@RestController
@RequestMapping("/api/v1/gateway")
@RequiredArgsConstructor
@Tag(name = "AI Gateway", description = "AI Proxy and Analytics Gateway")
public class GatewayController {

    private final GatewayService gatewayService;
    private final KafkaProducerService kafkaProducerService;

    @PostMapping("/chat")
    @PreAuthorize("hasPermission(null, 'GATEWAY_ACCESS')")
    @Operation(summary = "Process AI Chat Request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> chat(
            @Valid @RequestBody GatewayRequestDto requestDto,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        UUID userId = (UUID) request.getAttribute("userId");
        UUID apiKeyId = (UUID) request.getAttribute("apiKeyId");

        GatewayRequest internalRequest = GatewayRequest.builder()
                .tenantId(tenantId)
                .userId(userId)
                .apiKeyId(apiKeyId)
                .departmentId(requestDto.getDepartmentId())
                .provider(requestDto.getProvider())
                .model(requestDto.getModel())
                .systemPrompt(requestDto.getSystemPrompt())
                .userMessage(requestDto.getUserMessage())
                .temperature(requestDto.getTemperature() != null ? requestDto.getTemperature() : 0.7)
                .maxTokens(requestDto.getMaxTokens() != null ? requestDto.getMaxTokens() : 1000)
                .stream(requestDto.isStream())
                .build();
        
        if (requestDto.getMessages() != null) {
            internalRequest.setMessages(requestDto.getMessages().stream().map(m -> 
                GatewayRequest.Message.builder()
                    .role(m.getRole())
                    .content(m.getContent())
                    .build()
            ).toList());
        }

        GatewayResponse response = gatewayService.processRequest(internalRequest);

        Map<String, Object> openAiCompat = toOpenAIFormat(response);

        return ResponseEntity.ok(ApiResponse.success(openAiCompat));
    }

    private Map<String, Object> toOpenAIFormat(GatewayResponse r) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", "chatcmpl-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24));
        result.put("object", "chat.completion");
        result.put("model", r.getModel());
        result.put("provider", r.getProvider());
        result.put("finish_reason", r.getFinishReason());

        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "assistant");
        message.put("content", r.getResponseText());
        result.put("choices", List.of(Map.of("index", 0, "message", message, "finish_reason", r.getFinishReason() != null ? r.getFinishReason() : "stop")));

        result.put("usage", Map.of(
                "prompt_tokens", r.getPromptTokens(),
                "completion_tokens", r.getCompletionTokens(),
                "total_tokens", r.getTotalTokens()
        ));

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("costUsd", r.getCostUsd());
        metadata.put("latencyMs", r.getLatencyMs());
        metadata.put("actionTaken", r.getActionTaken() != null ? r.getActionTaken().name() : "ALLOW");
        metadata.put("issuesTriggered", r.getIssuesTriggered() != null ? r.getIssuesTriggered() : List.of());
        metadata.put("blocked", r.isBlocked());
        metadata.put("blockReason", r.getBlockReason());

        boolean hasPii = false, hasSecrets = false;
        if (r.getScanResults() != null) {
            for (GatewayResponse.ScanResultSummary sr : r.getScanResults()) {
                if ("PII_SCAN".equals(sr.getScannerName())) hasPii = true;
                if ("SECRET_SCAN".equals(sr.getScannerName())) hasSecrets = true;
            }
        }
        if (r.getIssuesTriggered() != null) {
            for (String issue : r.getIssuesTriggered()) {
                if (issue.contains("PII")) hasPii = true;
                if (issue.contains("SECRET")) hasSecrets = true;
            }
        }
        metadata.put("hasPii", hasPii);
        metadata.put("hasSecrets", hasSecrets);

        result.put("aegis_metadata", metadata);

        return result;
    }
}
