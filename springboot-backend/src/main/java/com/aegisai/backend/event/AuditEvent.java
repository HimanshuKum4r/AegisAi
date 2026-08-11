package com.aegisai.backend.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Kafka event payload for administrative audit events.
 * Published to aegis.audit.events topic.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEvent {

    private UUID eventId;
    private UUID tenantId;
    private UUID userId;
    private String eventType;
    private String resourceType;
    private String resourceId;
    private String action;
    private String description;
    private String ipAddress;
    private String userAgent;
    private String correlationId;
    private Map<String, Object> metadata;
    private boolean success;
    private String errorMessage;
    private Instant timestamp;
}
