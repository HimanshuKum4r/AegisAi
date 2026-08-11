package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.Tenant;
import com.aegisai.backend.exception.ResourceNotFoundException;
import com.aegisai.backend.repository.TenantRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenant")
@RequiredArgsConstructor
@Tag(name = "Tenant", description = "Tenant organization settings")
public class TenantController {

    private final TenantRepository tenantRepository;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get current tenant details")
    public ResponseEntity<ApiResponse<Tenant>> getCurrentTenant(HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant", tenantId.toString()));

        return ResponseEntity.ok(ApiResponse.success(tenant));
    }
}
