package com.aegisai.backend.api.dto.policy;

import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.domain.enums.PolicyCategory;
import com.aegisai.backend.domain.enums.PolicySeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class PolicyRequest {

    @NotBlank(message = "Name is required")
    private String name;

    private String description;

    @NotNull(message = "Category is required")
    private PolicyCategory category;

    @NotNull(message = "Action is required")
    private PolicyAction action;

    @NotNull(message = "Severity is required")
    private PolicySeverity severity;

    private List<Map<String, Object>> rules;

    private BigDecimal confidenceThreshold;

    private boolean isActive = true;

    private int priority = 100;
}
