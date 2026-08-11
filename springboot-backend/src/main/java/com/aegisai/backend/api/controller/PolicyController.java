package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.dto.policy.PolicyRequest;
import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.Policy;
import com.aegisai.backend.domain.entity.Tenant;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.domain.enums.AuditEventType;
import com.aegisai.backend.exception.DuplicateResourceException;
import com.aegisai.backend.exception.ResourceNotFoundException;
import com.aegisai.backend.repository.PolicyRepository;
import com.aegisai.backend.repository.TenantRepository;
import com.aegisai.backend.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/policies")
@RequiredArgsConstructor
@Tag(name = "Policies", description = "Security policy management endpoints")
public class PolicyController {

    private final PolicyRepository policyRepository;
    private final TenantRepository tenantRepository;
    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasPermission(null, 'POLICY_READ')")
    @Operation(summary = "List all policies for the tenant")
    public ResponseEntity<ApiResponse<List<Policy>>> getPolicies(HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        List<Policy> policies = policyRepository.findAllByTenantId(tenantId);
        return ResponseEntity.ok(ApiResponse.success(policies));
    }

    @PostMapping
    @PreAuthorize("hasPermission(null, 'POLICY_CREATE')")
    @Operation(summary = "Create a new security policy")
    public ResponseEntity<ApiResponse<Policy>> createPolicy(
            @Valid @RequestBody PolicyRequest policyRequest,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        if (policyRepository.existsByNameAndTenantId(policyRequest.getName(), tenantId)) {
            throw new DuplicateResourceException("A policy with this name already exists");
        }

        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant", tenantId.toString()));

        Policy policy = Policy.builder()
                .tenant(tenant)
                .name(policyRequest.getName())
                .description(policyRequest.getDescription())
                .category(policyRequest.getCategory())
                .action(policyRequest.getAction())
                .severity(policyRequest.getSeverity())
                .rules(policyRequest.getRules() != null ? policyRequest.getRules() : List.of())
                .confidenceThreshold(policyRequest.getConfidenceThreshold() != null ?
                        policyRequest.getConfidenceThreshold() : new java.math.BigDecimal("0.80"))
                .isActive(policyRequest.isActive())
                .priority(policyRequest.getPriority())
                .createdBy(user)
                .updatedBy(user)
                .build();

        Policy saved = policyRepository.save(policy);

        auditService.logResourceEvent(tenantId, user.getId(), AuditEventType.POLICY_CREATED,
                "Policy", saved.getId().toString(), "Create policy: " + saved.getName(), Map.of());

        return ResponseEntity.status(201).body(ApiResponse.success(saved));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'POLICY_UPDATE')")
    @Operation(summary = "Update an existing policy")
    public ResponseEntity<ApiResponse<Policy>> updatePolicy(
            @PathVariable UUID id,
            @Valid @RequestBody PolicyRequest policyRequest,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        Policy existing = policyRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Policy", id.toString()));

        if (!existing.getName().equals(policyRequest.getName()) &&
                policyRepository.existsByNameAndTenantId(policyRequest.getName(), tenantId)) {
            throw new DuplicateResourceException("A policy with this name already exists");
        }

        existing.setName(policyRequest.getName());
        existing.setDescription(policyRequest.getDescription());
        existing.setCategory(policyRequest.getCategory());
        existing.setAction(policyRequest.getAction());
        existing.setSeverity(policyRequest.getSeverity());
        existing.setRules(policyRequest.getRules() != null ? policyRequest.getRules() : List.of());
        if (policyRequest.getConfidenceThreshold() != null) {
            existing.setConfidenceThreshold(policyRequest.getConfidenceThreshold());
        }
        existing.setActive(policyRequest.isActive());
        existing.setPriority(policyRequest.getPriority());
        existing.setUpdatedBy(user);
        existing.setVersion(existing.getVersion() + 1);

        Policy saved = policyRepository.save(existing);

        auditService.logResourceEvent(tenantId, user.getId(), AuditEventType.POLICY_UPDATED,
                "Policy", saved.getId().toString(), "Update policy: " + saved.getName(), Map.of());

        return ResponseEntity.ok(ApiResponse.success(saved));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'POLICY_DELETE')")
    @Operation(summary = "Delete a policy")
    public ResponseEntity<ApiResponse<Void>> deletePolicy(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        Policy existing = policyRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Policy", id.toString()));

        policyRepository.delete(existing);

        auditService.logResourceEvent(tenantId, user.getId(), AuditEventType.POLICY_DELETED,
                "Policy", id.toString(), "Delete policy: " + existing.getName(), Map.of());

        return ResponseEntity.ok(ApiResponse.success("Policy deleted successfully", null));
    }

    @PatchMapping("/{id}/toggle")
    @PreAuthorize("hasPermission(null, 'POLICY_TOGGLE')")
    @Operation(summary = "Enable or disable a policy")
    public ResponseEntity<ApiResponse<Policy>> togglePolicy(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        Policy existing = policyRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Policy", id.toString()));

        boolean newStatus = !existing.isActive();
        existing.setActive(newStatus);
        existing.setUpdatedBy(user);
        existing.setVersion(existing.getVersion() + 1);

        Policy saved = policyRepository.save(existing);

        AuditEventType eventType = newStatus ? AuditEventType.POLICY_ENABLED : AuditEventType.POLICY_DISABLED;
        auditService.logResourceEvent(tenantId, user.getId(), eventType,
                "Policy", id.toString(), "Toggled policy status: " + saved.getName(), Map.of("isActive", newStatus));

        return ResponseEntity.ok(ApiResponse.success(saved));
    }
}
