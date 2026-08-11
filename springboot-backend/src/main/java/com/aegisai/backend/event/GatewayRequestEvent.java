package com.aegisai.backend.event;

import com.aegisai.backend.domain.enums.PolicyAction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Kafka event payload for each AI gateway request.
 * Published to aegis.gateway.requests topic asynchronously.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayRequestEvent {

    private UUID eventId;
    private UUID tenantId;
    private UUID userId;
    private UUID apiKeyId;
    private UUID departmentId;

    // Request metadata
    private String provider;
    private String model;
    private String correlationId;

    // Token and cost accounting
    private int promptTokens;
    private int completionTokens;
    private int totalTokens;
    private BigDecimal costUsd;
    private long latencyMs;

    // Security scan results
    private PolicyAction actionTaken;
    private boolean hasPii;
    private boolean hasSecrets;
    private boolean hasInjection;
    private boolean isToxic;
    private List<String> issuesTriggered;
    private boolean blocked;
    private String blockReason;

    private Instant timestamp;
}
