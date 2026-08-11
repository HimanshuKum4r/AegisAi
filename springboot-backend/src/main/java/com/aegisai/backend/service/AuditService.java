package com.aegisai.backend.service;

import com.aegisai.backend.domain.entity.AuditLog;
import com.aegisai.backend.domain.enums.AuditEventType;
import com.aegisai.backend.event.AuditEvent;
import com.aegisai.backend.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Audit logging service.
 * All audit writes are async and in a new transaction to
 * prevent audit failures from rolling back business operations.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final KafkaProducerService kafkaProducerService;

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(UUID tenantId, UUID userId, AuditEventType eventType,
                    String resourceType, String resourceId, String action,
                    String description, String ipAddress, String userAgent,
                    String correlationId, Map<String, Object> metadata,
                    boolean success, String errorMessage) {
        try {
            AuditLog auditLog = AuditLog.builder()
                    .tenantId(tenantId)
                    .userId(userId)
                    .eventType(eventType)
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .action(action)
                    .description(description)
                    .ipAddress(ipAddress)
                    .userAgent(userAgent)
                    .correlationId(correlationId)
                    .metadata(metadata != null ? metadata : Map.of())
                    .isSuccess(success)
                    .errorMessage(errorMessage)
                    .build();

            auditLogRepository.save(auditLog);

            // Publish to Kafka for async downstream consumers (SIEM, analytics)
            try {
                kafkaProducerService.publishAuditEvent(AuditEvent.builder()
                        .eventId(UUID.randomUUID())
                        .tenantId(tenantId)
                        .userId(userId)
                        .eventType(eventType != null ? eventType.name() : null)
                        .resourceType(resourceType)
                        .resourceId(resourceId)
                        .action(action)
                        .description(description)
                        .ipAddress(ipAddress)
                        .userAgent(userAgent)
                        .correlationId(correlationId)
                        .metadata(metadata != null ? metadata : Map.of())
                        .success(success)
                        .errorMessage(errorMessage)
                        .timestamp(Instant.now())
                        .build());
            } catch (Exception ke) {
                // Kafka failure must never break audit logging
                log.debug("Failed to publish audit event to Kafka: {}", ke.getMessage());
            }
        } catch (Exception e) {
            // Never let audit logging break the application
            log.error("Failed to write audit log: {}", e.getMessage());
        }
    }

    /**
     * Convenience methods for common audit events
     */
    public void logSuccess(UUID tenantId, UUID userId, AuditEventType eventType,
                           String action, String description) {
        log(tenantId, userId, eventType, null, null, action, description,
                null, null, null, Map.of(), true, null);
    }

    public void logFailure(UUID tenantId, UUID userId, AuditEventType eventType,
                           String action, String description, String errorMessage) {
        log(tenantId, userId, eventType, null, null, action, description,
                null, null, null, Map.of(), false, errorMessage);
    }

    public void logResourceEvent(UUID tenantId, UUID userId, AuditEventType eventType,
                                  String resourceType, String resourceId, String action,
                                  Map<String, Object> metadata) {
        log(tenantId, userId, eventType, resourceType, resourceId, action, null,
                null, null, null, metadata, true, null);
    }
}
