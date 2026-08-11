package com.aegisai.backend.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Kafka event payload for security violations.
 * Published to aegis.security.violations topic.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityViolationEvent {

    private UUID eventId;
    private UUID tenantId;
    private UUID userId;
    private UUID apiKeyId;

    private String violationType;   // PII, SECRET, INJECTION, TOXICITY
    private String severity;        // LOW, MEDIUM, HIGH, CRITICAL
    private String actionTaken;     // BLOCK, MASK, WARN
    private String policyName;
    private String description;
    private Map<String, Object> metadata;

    private Instant timestamp;
}
