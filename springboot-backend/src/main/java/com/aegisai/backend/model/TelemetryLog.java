package com.aegisai.backend.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "telemetry_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TelemetryLog {
    @Id
    private String id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "user_email", nullable = false)
    private String userEmail;

    @Column(name = "department_id", nullable = false)
    private String departmentId;

    @Column(name = "department_name", nullable = false)
    private String departmentName;

    @Column(nullable = false)
    private String provider;

    @Column(nullable = false)
    private String model;

    @Column(name = "prompt_text", nullable = false, length = 4000)
    private String promptText;

    @Column(name = "response_text", nullable = false, length = 4000)
    private String responseText;

    @Column(name = "prompt_tokens", nullable = false)
    private int promptTokens;

    @Column(name = "completion_tokens", nullable = false)
    private int completionTokens;

    @Column(name = "total_tokens", nullable = false)
    private int totalTokens;

    @Column(name = "cost_usd", nullable = false)
    private double costUsd;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "has_pii", nullable = false)
    private boolean hasPii;

    @Column(name = "has_secrets", nullable = false)
    private boolean hasSecrets;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_taken", nullable = false)
    private PolicyAction actionTaken;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "log_issues", joinColumns = @JoinColumn(name = "log_id"))
    @Column(name = "issue")
    private List<String> issuesTriggered;

    @Column(nullable = false)
    private LocalDateTime timestamp;
}
