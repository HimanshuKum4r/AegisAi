package com.aegisai.backend.controller;

import com.aegisai.backend.model.*;
import com.aegisai.backend.repository.PolicyRepository;
import com.aegisai.backend.repository.TenantRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/policies")
@CrossOrigin(origins = "*")
public class PolicyController {

    @Autowired
    private PolicyRepository policyRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @GetMapping
    public ResponseEntity<List<Policy>> getPolicies(HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        return ResponseEntity.ok(policyRepository.findByTenantId(tenantId));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SECURITY_AUDITOR')")
    public ResponseEntity<?> createPolicy(@RequestBody Map<String, Object> payload, HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        String name = (String) payload.get("name");
        PolicyType type = PolicyType.valueOf((String) payload.get("type"));
        PolicyAction action = PolicyAction.valueOf((String) payload.get("action"));
        Boolean active = (Boolean) payload.get("active");
        List<String> rules = (List<String>) payload.get("rules");

        Tenant tenant = tenantRepository.findById(tenantId).orElseThrow(() -> new RuntimeException("Tenant not found"));

        Policy policy = Policy.builder()
                .id("pol_" + UUID.randomUUID().toString().substring(0, 8))
                .name(name)
                .type(type)
                .action(action)
                .active(active != null ? active : true)
                .rules(rules)
                .tenant(tenant)
                .build();

        policyRepository.save(policy);
        return ResponseEntity.ok(policy);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SECURITY_AUDITOR')")
    public ResponseEntity<?> updatePolicy(@PathVariable String id, @RequestBody Map<String, Object> payload, HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        Policy policy = policyRepository.findById(id).orElseThrow(() -> new RuntimeException("Policy not found"));

        if (!policy.getTenant().getId().equals(tenantId)) {
            return ResponseEntity.status(403).body(Map.of("message", "Permission Denied: Tenant boundary mismatch"));
        }

        if (payload.containsKey("name")) {
            policy.setName((String) payload.get("name"));
        }
        if (payload.containsKey("action")) {
            policy.setAction(PolicyAction.valueOf((String) payload.get("action")));
        }
        if (payload.containsKey("active")) {
            policy.setActive((Boolean) payload.get("active"));
        }
        if (payload.containsKey("rules")) {
            policy.setRules((List<String>) payload.get("rules"));
        }

        policyRepository.save(policy);
        return ResponseEntity.ok(policy);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SECURITY_AUDITOR')")
    public ResponseEntity<?> deletePolicy(@PathVariable String id, HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        Policy policy = policyRepository.findById(id).orElseThrow(() -> new RuntimeException("Policy not found"));

        if (!policy.getTenant().getId().equals(tenantId)) {
            return ResponseEntity.status(403).body(Map.of("message", "Permission Denied: Tenant boundary mismatch"));
        }

        policyRepository.delete(policy);
        return ResponseEntity.ok(Map.of("status", "Security compliance policy deleted successfully"));
    }
}
