package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.dto.alert.AlertDto;
import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.BudgetAlert;
import com.aegisai.backend.repository.BudgetAlertRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/alerts")
@RequiredArgsConstructor
@Tag(name = "Alerts", description = "Get budget and security alerts")
public class AlertController {

    private final BudgetAlertRepository budgetAlertRepository;

    @GetMapping
    @PreAuthorize("hasPermission(null, 'ANALYTICS_READ')")
    @Operation(summary = "Get active alerts for the tenant")
    public ResponseEntity<ApiResponse<List<AlertDto>>> getAlerts(HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        List<BudgetAlert> alerts = budgetAlertRepository.findActiveAlertsByTenant(tenantId);

        List<AlertDto> dtos = alerts.stream().map(a -> AlertDto.builder()
                .id(a.getId().toString())
                .departmentName(a.getDepartment() != null ? a.getDepartment().getName() : "All Departments")
                .threshold(a.getThreshold())
                .message(a.getMessage())
                .currentSpend(a.getCurrentSpend())
                .budgetLimit(a.getBudgetLimit())
                .status(a.getStatus())
                .createdAt(a.getCreatedAt())
                .build()).collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(dtos));
    }
}
