package com.aegisai.backend.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "budget_alerts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BudgetAlert {
    @Id
    private String id;

    @Column(name = "department_id", nullable = false)
    private String departmentId;

    @Column(name = "department_name", nullable = false)
    private String departmentName;

    @Column(nullable = false)
    private int threshold;

    @Column(nullable = false)
    private String message;

    @Column(name = "current_spend", nullable = false)
    private double currentSpend;

    @Column(name = "budget_limit", nullable = false)
    private double budgetLimit;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;
}
