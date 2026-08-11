package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.Permission;
import com.aegisai.backend.domain.entity.Role;
import com.aegisai.backend.repository.PermissionRepository;
import com.aegisai.backend.repository.RoleRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
@Tag(name = "Roles & Permissions", description = "Query available roles and system permissions")
public class RoleController {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;

    @GetMapping
    @PreAuthorize("hasPermission(null, 'USER_READ')")
    @Operation(summary = "List all available roles")
    public ResponseEntity<ApiResponse<List<Role>>> getRoles() {
        return ResponseEntity.ok(ApiResponse.success(roleRepository.findAll()));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasPermission(null, 'USER_READ')")
    @Operation(summary = "List all available system permissions")
    public ResponseEntity<ApiResponse<List<Permission>>> getPermissions() {
        return ResponseEntity.ok(ApiResponse.success(permissionRepository.findAll()));
    }
}
