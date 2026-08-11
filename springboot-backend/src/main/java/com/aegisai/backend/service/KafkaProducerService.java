package com.aegisai.backend.service;

import com.aegisai.backend.event.AuditEvent;
import com.aegisai.backend.event.BudgetAlertEvent;
import com.aegisai.backend.event.GatewayRequestEvent;
import com.aegisai.backend.event.SecurityViolationEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * Kafka message producer service.
 *
 * All methods are @Async to avoid blocking the gateway request thread.
 * Failures are logged but never propagate back to the caller (fail-safe design).
 *
 * Topics (configured in application.yml):
 *   - aegis.gateway.requests    → Full telemetry for every AI request
 *   - aegis.security.violations → Only requests that triggered security events
 *   - aegis.audit.events        → Administrative / config changes
 *   - aegis.budget.alerts       → Budget threshold crossings
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class KafkaProducerService {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${aegis.kafka.topics.gateway-requests:aegis.gateway.requests}")
    private String gatewayRequestsTopic;

    @Value("${aegis.kafka.topics.security-violations:aegis.security.violations}")
    private String securityViolationsTopic;

    @Value("${aegis.kafka.topics.audit-events:aegis.audit.events}")
    private String auditEventsTopic;

    @Value("${aegis.kafka.topics.budget-alerts:aegis.budget.alerts}")
    private String budgetAlertsTopic;

    /**
     * Publishes a telemetry event for every processed AI gateway request.
     * Key: tenantId (ensures ordering per tenant within a partition)
     */
    @Async
    public void publishGatewayEvent(GatewayRequestEvent event) {
        send(gatewayRequestsTopic, event.getTenantId().toString(), event);
    }

    /**
     * Publishes a security violation event (PII, secrets, injection, toxicity).
     */
    @Async
    public void publishSecurityViolation(SecurityViolationEvent event) {
        send(securityViolationsTopic, event.getTenantId().toString(), event);
    }

    /**
     * Publishes a budget alert event when a department crosses a threshold.
     */
    @Async
    public void publishBudgetAlert(BudgetAlertEvent event) {
        send(budgetAlertsTopic, event.getTenantId().toString(), event);
    }

    /**
     * Publishes an administrative audit event (policy created, key revoked, etc.)
     */
    @Async
    public void publishAuditEvent(AuditEvent event) {
        send(auditEventsTopic, event.getTenantId().toString(), event);
    }

    private void send(String topic, String key, Object payload) {
        try {
            CompletableFuture<SendResult<String, Object>> future =
                    kafkaTemplate.send(topic, key, payload);

            future.whenComplete((result, ex) -> {
                if (ex != null) {
                    log.error("[Kafka] Failed to publish to topic={} key={}: {}",
                            topic, key, ex.getMessage());
                } else {
                    log.debug("[Kafka] Published to topic={} partition={} offset={}",
                            topic,
                            result.getRecordMetadata().partition(),
                            result.getRecordMetadata().offset());
                }
            });
        } catch (Exception e) {
            // Never let Kafka failure propagate to the gateway request thread
            log.error("[Kafka] Unexpected error publishing to topic={}: {}", topic, e.getMessage());
        }
    }
}
