package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.Department;
import com.aegisai.backend.domain.enums.PolicyAction;
import com.aegisai.backend.repository.DepartmentRepository;
import com.aegisai.backend.repository.TelemetryLogRepository;
import com.aegisai.backend.repository.UserRepository;
import com.aegisai.backend.domain.entity.TelemetryLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@Tag(name = "Analytics", description = "Usage analytics")
public class AnalyticsController {

    private final TelemetryLogRepository telemetryLogRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;

    @GetMapping("/spend-by-department")
    @PreAuthorize("hasPermission(null, 'DEPARTMENT_READ')")
    @Operation(summary = "Get spend analytics by department")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getSpendByDepartment(HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Instant since = Instant.now().minus(30, ChronoUnit.DAYS);
        List<TelemetryLog> logs = telemetryLogRepository.findByTenantIdAndDateRange(tenantId, since, Instant.now());

        Map<UUID, BigDecimal> spendByDept = logs.stream()
                .filter(l -> l.getDepartmentId() != null)
                .collect(Collectors.groupingBy(
                        TelemetryLog::getDepartmentId,
                        Collectors.reducing(BigDecimal.ZERO, TelemetryLog::getCostUsd, BigDecimal::add)));

        Set<UUID> deptIds = spendByDept.keySet();
        Map<UUID, String> deptNameMap = deptIds.isEmpty() ? Map.of()
                : departmentRepository.findAllById(deptIds).stream()
                        .collect(Collectors.toMap(Department::getId, Department::getName));

        List<Map<String, Object>> result = spendByDept.entrySet().stream()
                .map(e -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("departmentId", e.getKey().toString());
                    m.put("departmentName", deptNameMap.getOrDefault(e.getKey(), "Unknown"));
                    m.put("spend", e.getValue());
                    return m;
                })
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/overview")
    @PreAuthorize("hasPermission(null, 'ANALYTICS_READ')")
    @Operation(summary = "Get analytics overview for dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getOverview(HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Instant since = Instant.now().minus(30, ChronoUnit.DAYS);
        List<TelemetryLog> logs = telemetryLogRepository.findByTenantIdAndDateRange(tenantId, since, Instant.now());

        BigDecimal totalSpend = logs.stream()
                .map(TelemetryLog::getCostUsd)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long blockedRequests = logs.stream()
                .filter(l -> l.getActionTaken() == PolicyAction.BLOCK)
                .count();

        long piiEvents = logs.stream().filter(TelemetryLog::isHasPii).count();

        long activeUsers = userRepository.countByTenantId(tenantId);

        List<Map<String, Object>> spendTrend = logs.stream()
                .collect(Collectors.groupingBy(
                        l -> l.getCreatedAt().toString().substring(0, 10),
                        Collectors.reducing(BigDecimal.ZERO, TelemetryLog::getCostUsd, BigDecimal::add)))
                .entrySet().stream()
                .map(e -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("date", e.getKey());
                    m.put("spend", e.getValue());
                    return m;
                })
                .sorted(Comparator.comparing(m -> (String) m.get("date")))
                .collect(Collectors.toList());

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("totalSpend", totalSpend);
        overview.put("activeUsers", activeUsers);
        overview.put("blockedRequests", blockedRequests);
        overview.put("piiEvents", piiEvents);
        overview.put("spendTrend", spendTrend);

        return ResponseEntity.ok(ApiResponse.success(overview));
    }
}
