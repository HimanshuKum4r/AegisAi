package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.dto.telemetry.TelemetryLogDto;
import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.Department;
import com.aegisai.backend.domain.entity.TelemetryLog;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.repository.DepartmentRepository;
import com.aegisai.backend.repository.TelemetryLogRepository;
import com.aegisai.backend.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/telemetry")
@RequiredArgsConstructor
@Tag(name = "Telemetry & Analytics", description = "Query AI usage, costs, and security events")
public class TelemetryController {

    private final TelemetryLogRepository telemetryRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;

    @GetMapping("/logs")
    @PreAuthorize("hasPermission(null, 'GATEWAY_VIEW_LOGS')")
    @Operation(summary = "Get paginated telemetry logs")
    public ResponseEntity<ApiResponse<Page<TelemetryLogDto>>> getLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Pageable pageable = PageRequest.of(page, size);
        Page<TelemetryLog> logs = telemetryRepository.findAllByTenantIdOrderByCreatedAtDesc(tenantId, pageable);

        Set<UUID> userIds = logs.getContent().stream()
                .map(TelemetryLog::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<UUID> deptIds = logs.getContent().stream()
                .map(TelemetryLog::getDepartmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, String> userNameMap = userIds.isEmpty() ? Map.of()
                : userRepository.findAllById(userIds).stream()
                        .collect(Collectors.toMap(User::getId, u -> u.getEmail()));
        Map<UUID, String> deptNameMap = deptIds.isEmpty() ? Map.of()
                : departmentRepository.findAllById(deptIds).stream()
                        .collect(Collectors.toMap(Department::getId, Department::getName));

        Page<TelemetryLogDto> dtoPage = logs.map(log -> mapToDto(log, userNameMap, deptNameMap));
        return ResponseEntity.ok(ApiResponse.success(dtoPage));
    }

    @GetMapping("/stats/overview")
    @PreAuthorize("hasPermission(null, 'ANALYTICS_READ')")
    @Operation(summary = "Get high-level analytics overview for dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getOverviewStats(
            @RequestParam(defaultValue = "30") int days,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Instant since = Instant.now().minus(days, ChronoUnit.DAYS);

        List<TelemetryLog> logs = telemetryRepository.findByTenantIdAndDateRange(tenantId, since, Instant.now());

        long totalRequests = logs.size();
        long blockedRequests = logs.stream()
                .filter(l -> l.getActionTaken() == com.aegisai.backend.domain.enums.PolicyAction.BLOCK)
                .count();

        java.math.BigDecimal totalCost = logs.stream()
                .map(TelemetryLog::getCostUsd)
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);

        long avgLatency = totalRequests > 0
                ? logs.stream().mapToLong(TelemetryLog::getLatencyMs).sum() / totalRequests
                : 0;

        long piiCount = telemetryRepository.countByTenantIdAndHasPiiTrue(tenantId);
        long secretsCount = telemetryRepository.countByTenantIdAndHasSecretsTrue(tenantId);
        long injectionCount = telemetryRepository.countByTenantIdAndHasInjectionTrue(tenantId);

        Map<String, Object> stats = new HashMap<>();
        stats.put("totalRequests", totalRequests);
        stats.put("blockedRequests", blockedRequests);
        stats.put("totalCost", totalCost);
        stats.put("avgLatencyMs", avgLatency);
        stats.put("securityEvents", Map.of(
                "pii", piiCount,
                "secrets", secretsCount,
                "injections", injectionCount
        ));

        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    @GetMapping("/stats/daily")
    @PreAuthorize("hasPermission(null, 'ANALYTICS_READ')")
    @Operation(summary = "Get daily usage statistics for charting")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getDailyStats(
            @RequestParam(defaultValue = "30") int days,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Instant since = Instant.now().minus(days, ChronoUnit.DAYS);

        List<Object[]> rawStats = telemetryRepository.getDailyStatsByTenant(tenantId, since);

        List<Map<String, Object>> formatted = rawStats.stream().map(row -> {
            Map<String, Object> map = new HashMap<>();
            map.put("date", row[0].toString().substring(0, 10));
            map.put("requestCount", row[1]);
            map.put("totalCost", row[2]);
            map.put("avgLatency", row[3]);
            map.put("blockedCount", row[4]);
            return map;
        }).collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(formatted));
    }

    @GetMapping("/stats/models")
    @PreAuthorize("hasPermission(null, 'ANALYTICS_READ')")
    @Operation(summary = "Get usage breakdown by model")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getModelStats(
            @RequestParam(defaultValue = "30") int days,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Instant since = Instant.now().minus(days, ChronoUnit.DAYS);

        List<Object[]> rawStats = telemetryRepository.getModelStatsByTenant(tenantId, since);

        List<Map<String, Object>> formatted = rawStats.stream().map(row -> {
            Map<String, Object> map = new HashMap<>();
            map.put("model", row[0]);
            map.put("provider", row[1]);
            map.put("requestCount", row[2]);
            map.put("totalCost", row[3]);
            map.put("avgLatency", row[4]);
            return map;
        }).collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(formatted));
    }

    private TelemetryLogDto mapToDto(TelemetryLog log, Map<UUID, String> userNameMap, Map<UUID, String> deptNameMap) {
        return TelemetryLogDto.builder()
                .id(log.getId().toString())
                .timestamp(log.getCreatedAt())
                .provider(log.getProvider())
                .model(log.getModel())
                .promptTokens(log.getPromptTokens())
                .completionTokens(log.getCompletionTokens())
                .totalTokens(log.getTotalTokens())
                .costUsd(log.getCostUsd())
                .latencyMs(log.getLatencyMs())
                .actionTaken(log.getActionTaken())
                .hasPii(log.isHasPii())
                .hasSecrets(log.isHasSecrets())
                .hasInjection(log.isHasInjection())
                .issuesTriggered(log.getIssuesTriggered())
                .userEmail(log.getUserId() != null ? userNameMap.getOrDefault(log.getUserId(), "unknown") : null)
                .departmentName(log.getDepartmentId() != null ? deptNameMap.getOrDefault(log.getDepartmentId(), "unknown") : null)
                .build();
    }
}
