package com.aegisai.backend.domain.entity;

import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.PolicyCategory;
import com.aegisai.backend.domain.enums.PolicySeverity;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.Type;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "policies")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Policy {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "category", nullable = false, length = 50)
    private PolicyCategory category;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "action", nullable = false, length = 20)
    @Builder.Default
    private PolicyAction action = PolicyAction.BLOCK;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "severity", nullable = false, length = 20)
    @Builder.Default
    private PolicySeverity severity = PolicySeverity.HIGH;

    /**
     * rules: JSONB array of rule definitions.
     * Structure depends on category:
     *   PII_SCAN:          [{"type": "CREDIT_CARD"}, {"type": "EMAIL"}, ...]
     *   SECRET_SCAN:       [{"type": "AWS_KEY"}, {"type": "GITHUB_TOKEN"}, ...]
     *   KEYWORD_FILTER:    [{"keyword": "xxx", "caseSensitive": false}, ...]
     *   PROMPT_INJECTION:  [{"pattern": "ignore previous", "regex": false}, ...]
     *   CUSTOM:            [{"regex": "pattern", "description": "text"}, ...]
     */
    @Type(JsonType.class)
    @Column(name = "rules", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<Map<String, Object>> rules = new ArrayList<>();

    @Column(name = "confidence_threshold", nullable = false, precision = 5, scale = 4)
    @Builder.Default
    private BigDecimal confidenceThreshold = new BigDecimal("0.8000");

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @Column(name = "version", nullable = false)
    @Builder.Default
    private int version = 1;

    @Column(name = "priority", nullable = false)
    @Builder.Default
    private int priority = 100;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
