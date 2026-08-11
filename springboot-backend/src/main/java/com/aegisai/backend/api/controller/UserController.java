package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.domain.enums.AuditEventType;
import com.aegisai.backend.exception.ResourceNotFoundException;
import com.aegisai.backend.repository.UserRepository;
import com.aegisai.backend.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "User Management", description = "Manage team members within the tenant")
public class UserController {

    private final UserRepository userRepository;
    private final AuditService auditService;

    // DTO for inline use
    @Data
    static class UpdateUserRequest {
        @NotBlank
        private String firstName;
        @NotBlank
        private String lastName;
        private boolean active;
    }

    @GetMapping
    @PreAuthorize("hasPermission(null, 'USER_READ')")
    @Operation(summary = "List all users in the tenant")
    public ResponseEntity<ApiResponse<Page<User>>> getUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Page<User> users = userRepository.findAllByTenantId(tenantId, PageRequest.of(page, size));
        return ResponseEntity.ok(ApiResponse.success(users));
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get current authenticated user profile")
    public ResponseEntity<ApiResponse<User>> getCurrentUser(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(ApiResponse.success(user));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'USER_UPDATE')")
    @Operation(summary = "Update a user's profile details")
    public ResponseEntity<ApiResponse<User>> updateUser(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest dto,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User currentUser = (User) authentication.getPrincipal();

        User existing = userRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("User", id.toString()));

        existing.setFirstName(dto.getFirstName());
        existing.setLastName(dto.getLastName());
        existing.setActive(dto.isActive());

        User saved = userRepository.save(existing);

        auditService.logResourceEvent(tenantId, currentUser.getId(), AuditEventType.USER_UPDATED,
                "User", id.toString(), "Updated user: " + saved.getEmail(), Map.of());

        return ResponseEntity.ok(ApiResponse.success(saved));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'USER_DELETE')")
    @Operation(summary = "Deactivate a user account")
    public ResponseEntity<ApiResponse<Void>> deactivateUser(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User currentUser = (User) authentication.getPrincipal();

        // Prevent self-deletion
        if (id.equals(currentUser.getId())) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("SELF_DELETE_NOT_ALLOWED", "You cannot deactivate your own account"));
        }

        User existing = userRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("User", id.toString()));

        existing.setActive(false);
        userRepository.save(existing);

        auditService.logResourceEvent(tenantId, currentUser.getId(), AuditEventType.USER_DEACTIVATED,
                "User", id.toString(), "Deactivated user: " + existing.getEmail(), Map.of());

        return ResponseEntity.ok(ApiResponse.success("User deactivated", null));
    }
}
