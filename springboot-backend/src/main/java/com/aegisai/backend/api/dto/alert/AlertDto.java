package com.aegisai.backend.api.dto.alert;

import com.aegisai.backend.domain.enums.BudgetAlertStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AlertDto {

    private String id;
    private String departmentName;
    private int threshold;
    private String message;
    private BigDecimal currentSpend;
    private BigDecimal budgetLimit;
    private BudgetAlertStatus status;
    private Instant createdAt;
}
