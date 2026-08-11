package com.aegisai.backend.domain.entity;

import com.aegisai.backend.domain.enums.PolicyAction;
import io.hypersistence.utils.hibernate.type.array.StringArrayType;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.Type;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "telemetry_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TelemetryLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "department_id")
    private UUID departmentId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "api_key_id")
    private UUID apiKeyId;

    @Column(name = "correlation_id", length = 50)
    private String correlationId;

    @Column(name = "provider", nullable = false, length = 100)
    private String provider;

    @Column(name = "model", nullable = false, length = 255)
    private String model;

    @Column(name = "prompt_tokens", nullable = false)
    @Builder.Default
    private int promptTokens = 0;

    @Column(name = "completion_tokens", nullable = false)
    @Builder.Default
    private int completionTokens = 0;

    @Column(name = "total_tokens", nullable = false)
    @Builder.Default
    private int totalTokens = 0;

    @Column(name = "cost_usd", nullable = false, precision = 12, scale = 8)
    @Builder.Default
    private BigDecimal costUsd = BigDecimal.ZERO;

    @Column(name = "latency_ms", nullable = false)
    @Builder.Default
    private long latencyMs = 0;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "action_taken", nullable = false, length = 20)
    @Builder.Default
    private PolicyAction actionTaken = PolicyAction.ALLOW;

    @Column(name = "has_pii", nullable = false)
    @Builder.Default
    private boolean hasPii = false;

    @Column(name = "has_secrets", nullable = false)
    @Builder.Default
    private boolean hasSecrets = false;

    @Column(name = "has_injection", nullable = false)
    @Builder.Default
    private boolean hasInjection = false;

    @Type(JsonType.class)
    @Column(name = "scan_results", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<Map<String, Object>> scanResults = new ArrayList<>();

    @Column(name = "issues_triggered", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private String[] issuesTriggered = new String[0];

    @Column(name = "is_streaming", nullable = false)
    @Builder.Default
    private boolean isStreaming = false;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
