package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.dto.apikey.ApiKeyRequest;
import com.aegisai.backend.api.dto.apikey.ApiKeyResponse;
import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.ApiKey;
import com.aegisai.backend.domain.entity.Department;
import com.aegisai.backend.domain.entity.Tenant;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.domain.enums.ApiKeyStatus;
import com.aegisai.backend.domain.enums.AuditEventType;
import com.aegisai.backend.exception.ResourceNotFoundException;
import com.aegisai.backend.repository.ApiKeyRepository;
import com.aegisai.backend.repository.DepartmentRepository;
import com.aegisai.backend.security.RefreshTokenService;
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

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/api-keys")
@RequiredArgsConstructor
@Tag(name = "API Keys", description = "Manage gateway API keys")
public class ApiKeyController {

    private final ApiKeyRepository apiKeyRepository;
    private final DepartmentRepository departmentRepository;
    private final AuditService auditService;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @GetMapping
    @PreAuthorize("hasPermission(null, 'API_KEY_READ')")
    @Operation(summary = "List active API keys for the tenant")
    public ResponseEntity<ApiResponse<List<ApiKey>>> getApiKeys(HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        List<ApiKey> keys = apiKeyRepository.findActiveKeysByTenant(tenantId);
        return ResponseEntity.ok(ApiResponse.success(keys));
    }

    @PostMapping
    @PreAuthorize("hasPermission(null, 'API_KEY_CREATE')")
    @Operation(summary = "Generate a new API key")
    public ResponseEntity<ApiResponse<ApiKeyResponse>> createApiKey(
            @Valid @RequestBody ApiKeyRequest keyRequest,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        Department department = null;
        if (keyRequest.getDepartmentId() != null) {
            department = departmentRepository.findByIdAndTenantId(keyRequest.getDepartmentId(), tenantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Department", keyRequest.getDepartmentId().toString()));
        }

        String rawToken = generateSecureToken();
        String keyPrefix = rawToken.substring(0, 8);
        String keyHash = RefreshTokenService.sha256(rawToken);

        ApiKey apiKey = ApiKey.builder()
                .tenant(user.getTenant())
                .user(user)
                .department(department)
                .name(keyRequest.getName())
                .keyPrefix(keyPrefix)
                .keyHash(keyHash)
                .rateLimitRpm(keyRequest.getRateLimitRpm())
                .status(ApiKeyStatus.ACTIVE)
                .scopes(new String[]{"GATEWAY_ACCESS"})
                .build();

        ApiKey saved = apiKeyRepository.save(apiKey);

        auditService.logResourceEvent(tenantId, user.getId(), AuditEventType.API_KEY_CREATED,
                "ApiKey", saved.getId().toString(), "Create API key: " + saved.getName(), Map.of());

        return ResponseEntity.status(201).body(ApiResponse.success(
                ApiKeyResponse.builder().apiKey(saved).rawKey(rawToken).build()
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'API_KEY_REVOKE')")
    @Operation(summary = "Revoke an API key")
    public ResponseEntity<ApiResponse<Void>> revokeApiKey(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        ApiKey existing = apiKeyRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("ApiKey", id.toString()));

        existing.setStatus(ApiKeyStatus.REVOKED);
        apiKeyRepository.save(existing);

        auditService.logResourceEvent(tenantId, user.getId(), AuditEventType.API_KEY_REVOKED,
                "ApiKey", id.toString(), "Revoke API key: " + existing.getName(), Map.of());

        return ResponseEntity.ok(ApiResponse.success("API key revoked successfully", null));
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[32]; // 256 bits
        SECURE_RANDOM.nextBytes(bytes);
        return "aegis_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
