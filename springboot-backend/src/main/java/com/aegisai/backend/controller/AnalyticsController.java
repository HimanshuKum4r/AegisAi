package com.aegisai.backend.controller;

import com.aegisai.backend.model.*;
import com.aegisai.backend.repository.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class AnalyticsController {

    @Autowired
    private TelemetryLogRepository telemetryLogRepository;

    @Autowired
    private BudgetAlertRepository budgetAlertRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @GetMapping("/telemetry")
    public ResponseEntity<List<TelemetryLog>> getTelemetryLogs(HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        return ResponseEntity.ok(telemetryLogRepository.findByTenantIdOrderByTimestampDesc(tenantId));
    }

    @GetMapping("/alerts")
    public ResponseEntity<List<BudgetAlert>> getBudgetAlerts(HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        return ResponseEntity.ok(budgetAlertRepository.findByTenantIdOrderByCreatedAtDesc(tenantId));
    }

    @GetMapping("/analytics/overview")
    public ResponseEntity<?> getOverviewMetrics(HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        List<TelemetryLog> logs = telemetryLogRepository.findByTenantIdOrderByTimestampDesc(tenantId);

        double totalSpend = logs.stream().mapToDouble(TelemetryLog::getCostUsd).sum();
        long activeUsers = logs.stream().map(TelemetryLog::getUserEmail).distinct().count();
        long blockedRequests = logs.stream().filter(l -> l.getActionTaken() == PolicyAction.BLOCK).count();
        long piiEvents = logs.stream().filter(l -> l.isHasPii() || l.isHasSecrets()).count();

        // Weekly Day-by-Day Aggregations (formatted as Mon, Tue, etc.)
        DateTimeFormatter df = DateTimeFormatter.ofPattern("EEE");
        Map<String, Double> chartAgg = logs.stream().collect(Collectors.groupingBy(
                log -> log.getTimestamp().format(df),
                LinkedHashMap::new,
                Collectors.summingDouble(TelemetryLog::getCostUsd)
        ));

        List<Map<String, Object>> spendTrend = new ArrayList<>();
        // Seed default trailing 7 active days so charts are always populated cleanly
        String[] days = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        for (String day : days) {
            double spend = chartAgg.getOrDefault(day, 0.0);
            spendTrend.add(Map.of("date", day, "spend", spend));
        }

        return ResponseEntity.ok(Map.of(
                "totalSpend", totalSpend,
                "activeUsers", activeUsers,
                "blockedRequests", blockedRequests,
                "piiEvents", piiEvents,
                "spendTrend", spendTrend
        ));
    }

    @GetMapping("/analytics/spend-by-model")
    public ResponseEntity<?> getSpendByModel(HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        List<TelemetryLog> logs = telemetryLogRepository.findByTenantIdOrderByTimestampDesc(tenantId);

        Map<String, List<TelemetryLog>> group = logs.stream().collect(Collectors.groupingBy(TelemetryLog::getModel));
        List<Map<String, Object>> res = new ArrayList<>();

        group.forEach((model, logList) -> {
            double spend = logList.stream().mapToDouble(TelemetryLog::getCostUsd).sum();
            long count = logList.size();
            res.add(Map.of("model", model, "spend", spend, "requests", count));
        });

        // Sort descending
        res.sort((a, b) -> Double.compare((Double)b.get("spend"), (Double)a.get("spend")));
        return ResponseEntity.ok(res);
    }

    @GetMapping("/analytics/spend-by-department")
    public ResponseEntity<?> getSpendByDepartment(HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        List<Department> departments = departmentRepository.findByTenantId(tenantId);
        List<TelemetryLog> logs = telemetryLogRepository.findByTenantIdOrderByTimestampDesc(tenantId);

        List<Map<String, Object>> res = new ArrayList<>();
        for (Department d : departments) {
            double spend = logs.stream()
                    .filter(l -> l.getDepartmentId().equals(d.getId()))
                    .mapToDouble(TelemetryLog::getCostUsd)
                    .sum();
            res.add(Map.of("id", d.getId(), "departmentName", d.getName(), "spend", spend));
        }

        res.sort((a, b) -> Double.compare((Double)b.get("spend"), (Double)a.get("spend")));
        return ResponseEntity.ok(res);
    }

    @GetMapping("/analytics/spend-by-user")
    public ResponseEntity<?> getSpendByUser(HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        List<TelemetryLog> logs = telemetryLogRepository.findByTenantIdOrderByTimestampDesc(tenantId);

        Map<String, Double> group = logs.stream().collect(Collectors.groupingBy(
                TelemetryLog::getUserEmail,
                Collectors.summingDouble(TelemetryLog::getCostUsd)
        ));

        List<Map<String, Object>> res = new ArrayList<>();
        group.forEach((email, spend) -> {
            res.add(Map.of("userEmail", email, "spend", spend));
        });

        res.sort((a, b) -> Double.compare((Double)b.get("spend"), (Double)a.get("spend")));
        return ResponseEntity.ok(res);
    }
}
