package com.aegisai.backend.service;

import com.aegisai.backend.domain.entity.AuditLog;
import com.aegisai.backend.domain.enums.AuditEventType;
import com.aegisai.backend.domain.enums.BudgetAlertStatus;
import com.aegisai.backend.event.AuditEvent;
import com.aegisai.backend.event.BudgetAlertEvent;
import com.aegisai.backend.event.GatewayRequestEvent;
import com.aegisai.backend.event.SecurityViolationEvent;
import com.aegisai.backend.repository.AuditLogRepository;
import com.aegisai.backend.repository.BudgetAlertRepository;
import com.aegisai.backend.repository.TenantRepository;
import com.aegisai.backend.domain.entity.Tenant;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Kafka consumers for all event topics.
 *
 * Design principles:
 * - Idempotency: duplicate events are detected and skipped via kafka_idempotency table.
 * - Retry: transient failures retry with exponential backoff.
 * - DLQ: permanent failures go to dead-letter topic for monitoring.
 * - Budget accounting: NEVER performed by consumers (gateway handles it synchronously).
 * - Telemetry: gateway writes directly to PostgreSQL; consumer provides async analytics path.
 * - Kafka failures: logged but never block the gateway.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class KafkaConsumerService {

    private final AuditLogRepository auditLogRepository;
    private final BudgetAlertRepository budgetAlertRepository;
    private final TenantRepository tenantRepository;

    @PersistenceContext
    private EntityManager entityManager;

    // ============================================================
    // TELEMETRY CONSUMER - aegis.gateway.requests
    // ============================================================
    // Consumer group: telemetry-consumer
    // Purpose: async analytics, aggregation, external system sync
    // Note: gateway already writes telemetry to PostgreSQL synchronously.
    //       This consumer provides a secondary path for downstream analytics.

    @RetryableTopic(
            backoff = @Backoff(delay = 1000, multiplier = 2, maxDelay = 10000),
            attempts = "3",
            kafkaTemplate = "kafkaTemplate"
    )
    @KafkaListener(
            topics = "${aegis.kafka.topics.gateway-requests:aegis.gateway.requests}",
            groupId = "telemetry-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumeTelemetryEvent(@Payload GatewayRequestEvent event,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {
        if (isDuplicate("telemetry-consumer", topic, event.getEventId().toString())) {
            log.debug("[Kafka] Skipping duplicate telemetry event: {}", event.getEventId());
            return;
        }

        try {
            // Telemetry is already persisted by gateway to PostgreSQL.
            // Consumer can perform analytics aggregation here.
            log.info("[Kafka][Telemetry] tenant={} provider={} model={} tokens={} cost={} blocked={}",
                    event.getTenantId(), event.getProvider(), event.getModel(),
                    event.getTotalTokens(), event.getCostUsd(), event.isBlocked());

            markProcessed("telemetry-consumer", topic, event.getEventId().toString());
        } catch (Exception e) {
            log.error("[Kafka][Telemetry] Failed to process event {}: {}",
                    event.getEventId(), e.getMessage());
            throw e; // let retry mechanism handle
        }
    }

    // ============================================================
    // SECURITY VIOLATION CONSUMER - aegis.security.violations
    // ============================================================
    // Consumer group: security-consumer
    // Purpose: security event logging, alerting, SIEM integration

    @RetryableTopic(
            backoff = @Backoff(delay = 1000, multiplier = 2, maxDelay = 10000),
            attempts = "3",
            kafkaTemplate = "kafkaTemplate"
    )
    @KafkaListener(
            topics = "${aegis.kafka.topics.security-violations:aegis.security.violations}",
            groupId = "security-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumeSecurityViolation(@Payload SecurityViolationEvent event,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {
        if (isDuplicate("security-consumer", topic, event.getEventId().toString())) {
            log.debug("[Kafka] Skipping duplicate security event: {}", event.getEventId());
            return;
        }

        try {
            // Log security violation as audit record
            AuditLog auditLog = AuditLog.builder()
                    .tenantId(event.getTenantId())
                    .userId(event.getUserId())
                    .eventType(AuditEventType.SECURITY_VIOLATION)
                    .resourceType("GATEWAY_REQUEST")
                    .action(event.getActionTaken())
                    .description(String.format("[%s] %s", event.getViolationType(), event.getDescription()))
                    .correlationId(event.getEventId().toString())
                    .metadata(event.getMetadata() != null ? event.getMetadata() : Map.of())
                    .isSuccess(!"BLOCK".equals(event.getActionTaken()))
                    .build();
            auditLogRepository.save(auditLog);

            log.info("[Kafka][Security] tenant={} type={} action={} issues={}",
                    event.getTenantId(), event.getViolationType(),
                    event.getActionTaken(), event.getDescription());

            markProcessed("security-consumer", topic, event.getEventId().toString());
        } catch (Exception e) {
            log.error("[Kafka][Security] Failed to process event {}: {}",
                    event.getEventId(), e.getMessage());
            throw e;
        }
    }

    // ============================================================
    // AUDIT EVENT CONSUMER - aegis.audit.events
    // ============================================================
    // Consumer group: audit-consumer
    // Purpose: secondary audit persistence, external SIEM forwarding

    @RetryableTopic(
            backoff = @Backoff(delay = 1000, multiplier = 2, maxDelay = 10000),
            attempts = "3",
            kafkaTemplate = "kafkaTemplate"
    )
    @KafkaListener(
            topics = "${aegis.kafka.topics.audit-events:aegis.audit.events}",
            groupId = "audit-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumeAuditEvent(@Payload AuditEvent event,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {
        if (isDuplicate("audit-consumer", topic, event.getEventId().toString())) {
            log.debug("[Kafka] Skipping duplicate audit event: {}", event.getEventId());
            return;
        }

        try {
            AuditLog auditLog = AuditLog.builder()
                    .tenantId(event.getTenantId())
                    .userId(event.getUserId())
                    .eventType(parseAuditEventType(event.getEventType()))
                    .resourceType(event.getResourceType())
                    .resourceId(event.getResourceId())
                    .action(event.getAction())
                    .description(event.getDescription())
                    .ipAddress(event.getIpAddress())
                    .userAgent(event.getUserAgent())
                    .correlationId(event.getCorrelationId())
                    .metadata(event.getMetadata() != null ? event.getMetadata() : Map.of())
                    .isSuccess(event.isSuccess())
                    .errorMessage(event.getErrorMessage())
                    .build();
            auditLogRepository.save(auditLog);

            log.info("[Kafka][Audit] tenant={} user={} type={} action={}",
                    event.getTenantId(), event.getUserId(),
                    event.getEventType(), event.getAction());

            markProcessed("audit-consumer", topic, event.getEventId().toString());
        } catch (Exception e) {
            log.error("[Kafka][Audit] Failed to process event {}: {}",
                    event.getEventId(), e.getMessage());
            throw e;
        }
    }

    // ============================================================
    // BUDGET ALERT CONSUMER - aegis.budget.alerts
    // ============================================================
    // Consumer group: budget-alert-consumer
    // Purpose: budget alert notifications, threshold tracking
    // NOTE: Does NOT update budget spend (gateway handles that synchronously)

    @RetryableTopic(
            backoff = @Backoff(delay = 1000, multiplier = 2, maxDelay = 10000),
            attempts = "3",
            kafkaTemplate = "kafkaTemplate"
    )
    @KafkaListener(
            topics = "${aegis.kafka.topics.budget-alerts:aegis.budget.alerts}",
            groupId = "budget-alert-consumer",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void consumeBudgetAlert(@Payload BudgetAlertEvent event,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {
        if (isDuplicate("budget-alert-consumer", topic, event.getEventId().toString())) {
            log.debug("[Kafka] Skipping duplicate budget alert: {}", event.getEventId());
            return;
        }

        try {
            Optional<Tenant> tenantOpt = tenantRepository.findById(event.getTenantId());
            if (tenantOpt.isEmpty()) {
                log.warn("[Kafka][BudgetAlert] Tenant not found: {}", event.getTenantId());
                markProcessed("budget-alert-consumer", topic, event.getEventId().toString());
                return;
            }

            boolean exists = budgetAlertRepository.existsByDepartment_IdAndThresholdAndStatus(
                    event.getDepartmentId(), event.getThreshold(), BudgetAlertStatus.ACTIVE);
            if (exists) {
                log.debug("[Kafka][BudgetAlert] Alert already exists for dept={} threshold={}",
                        event.getDepartmentId(), event.getThreshold());
                markProcessed("budget-alert-consumer", topic, event.getEventId().toString());
                return;
            }

            com.aegisai.backend.domain.entity.BudgetAlert alert =
                    com.aegisai.backend.domain.entity.BudgetAlert.builder()
                            .tenant(tenantOpt.get())
                            .department(event.getDepartmentId() != null
                                    ? entityManager.getReference(com.aegisai.backend.domain.entity.Department.class,
                                            event.getDepartmentId())
                                    : null)
                            .threshold(event.getThreshold())
                            .message(event.getMessage())
                            .currentSpend(event.getCurrentSpend() != null
                                    ? event.getCurrentSpend() : BigDecimal.ZERO)
                            .budgetLimit(event.getBudgetLimit() != null
                                    ? event.getBudgetLimit() : BigDecimal.ZERO)
                            .status(BudgetAlertStatus.ACTIVE)
                            .build();
            budgetAlertRepository.save(alert);

            log.info("[Kafka][BudgetAlert] tenant={} dept={} threshold={} spend={}/{}",
                    event.getTenantId(), event.getDepartmentId(),
                    event.getThreshold(), event.getCurrentSpend(), event.getBudgetLimit());

            markProcessed("budget-alert-consumer", topic, event.getEventId().toString());
        } catch (Exception e) {
            log.error("[Kafka][BudgetAlert] Failed to process event {}: {}",
                    event.getEventId(), e.getMessage());
            throw e;
        }
    }

    // ============================================================
    // DLT HANDLER
    // ============================================================

    @DltHandler
    @Transactional
    public void handleDlt(@Payload String payload,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            @Header(KafkaHeaders.EXCEPTION_MESSAGE) String error) {
        log.warn("[Kafka][DLQ] topic={} partition={} offset={} error={}",
                topic, partition, offset, error);

        try {
            entityManager.createNativeQuery(
                    "INSERT INTO kafka_dlq_events (topic, consumer_group, event_id, payload_summary, error_message, retry_count) " +
                    "VALUES (:topic, :consumerGroup, :eventId, :payload, :error, :retryCount)")
                    .setParameter("topic", topic)
                    .setParameter("consumerGroup", extractConsumerGroup(topic))
                    .setParameter("eventId", extractEventId(payload))
                    .setParameter("payload", truncate(payload, 1000))
                    .setParameter("error", error)
                    .setParameter("retryCount", 3)
                    .executeUpdate();
        } catch (Exception e) {
            log.error("[Kafka][DLQ] Failed to persist DLQ record: {}", e.getMessage());
        }
    }

    // ============================================================
    // IDEMPOTENCY HELPERS
    // ============================================================

    private boolean isDuplicate(String consumerGroup, String topic, String eventId) {
        try {
            Long count = (Long) entityManager.createNativeQuery(
                    "SELECT COUNT(*) FROM kafka_idempotency WHERE topic = :topic AND event_id = :eventId AND consumer_group = :consumerGroup")
                    .setParameter("topic", topic)
                    .setParameter("eventId", eventId)
                    .setParameter("consumerGroup", consumerGroup)
                    .getSingleResult();
            return count > 0;
        } catch (Exception e) {
            log.warn("[Kafka] Idempotency check failed, assuming not duplicate: {}", e.getMessage());
            return false;
        }
    }

    private void markProcessed(String consumerGroup, String topic, String eventId) {
        try {
            int updated = entityManager.createNativeQuery(
                    "INSERT INTO kafka_idempotency (topic, event_id, consumer_group) " +
                    "VALUES (:topic, :eventId, :consumerGroup) ON CONFLICT DO NOTHING")
                    .setParameter("topic", topic)
                    .setParameter("eventId", eventId)
                    .setParameter("consumerGroup", consumerGroup)
                    .executeUpdate();
        } catch (Exception e) {
            log.warn("[Kafka] Failed to mark event as processed: {}", e.getMessage());
        }
    }

    private AuditEventType parseAuditEventType(String type) {
        if (type == null) return AuditEventType.LOGIN;
        try {
            return AuditEventType.valueOf(type);
        } catch (IllegalArgumentException e) {
            return AuditEventType.LOGIN;
        }
    }

    private String extractConsumerGroup(String topic) {
        if (topic.contains("security")) return "security-consumer";
        if (topic.contains("audit")) return "audit-consumer";
        if (topic.contains("budget")) return "budget-alert-consumer";
        if (topic.contains("gateway")) return "telemetry-consumer";
        return "unknown";
    }

    private String extractEventId(String payload) {
        try {
            int idx = payload.indexOf("\"eventId\"");
            if (idx < 0) return "unknown";
            int colonIdx = payload.indexOf(':', idx);
            int quoteStart = payload.indexOf('"', colonIdx + 1);
            int quoteEnd = payload.indexOf('"', quoteStart + 1);
            return payload.substring(quoteStart + 1, quoteEnd);
        } catch (Exception e) {
            return "unknown";
        }
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return null;
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }
}
