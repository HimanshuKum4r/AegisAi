package com.aegisai.backend.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Kafka event payload for budget threshold alerts.
 * Published to aegis.budget.alerts topic.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BudgetAlertEvent {

    private UUID eventId;
    private UUID tenantId;
    private UUID departmentId;
    private int threshold;
    private String message;
    private BigDecimal currentSpend;
    private BigDecimal budgetLimit;
    private Instant timestamp;
}
