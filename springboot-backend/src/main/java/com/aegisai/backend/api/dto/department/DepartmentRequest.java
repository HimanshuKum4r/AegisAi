package com.aegisai.backend.api.dto.department;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class DepartmentRequest {

    @NotBlank(message = "Name is required")
    private String name;

    private String description;

    @NotNull(message = "Budget limit is required")
    @PositiveOrZero(message = "Budget limit must be zero or positive")
    private BigDecimal budgetLimit;
}
