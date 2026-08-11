package com.aegisai.backend.api.controller;

import com.aegisai.backend.api.dto.department.DepartmentRequest;
import com.aegisai.backend.api.response.ApiResponse;
import com.aegisai.backend.domain.entity.Department;
import com.aegisai.backend.domain.entity.User;
import com.aegisai.backend.domain.enums.AuditEventType;
import com.aegisai.backend.exception.DuplicateResourceException;
import com.aegisai.backend.exception.ResourceNotFoundException;
import com.aegisai.backend.repository.DepartmentRepository;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/departments")
@RequiredArgsConstructor
@Tag(name = "Departments", description = "Manage organizational departments and budgets")
public class DepartmentController {

    private final DepartmentRepository departmentRepository;
    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasPermission(null, 'DEPARTMENT_READ')")
    @Operation(summary = "List all departments")
    public ResponseEntity<ApiResponse<List<Department>>> getDepartments(HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        List<Department> departments = departmentRepository.findAllByTenantId(tenantId);
        return ResponseEntity.ok(ApiResponse.success(departments));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'DEPARTMENT_READ')")
    @Operation(summary = "Get a specific department")
    public ResponseEntity<ApiResponse<Department>> getDepartment(
            @PathVariable UUID id,
            HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        Department department = departmentRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Department", id.toString()));
        return ResponseEntity.ok(ApiResponse.success(department));
    }

    @PostMapping
    @PreAuthorize("hasPermission(null, 'DEPARTMENT_CREATE')")
    @Operation(summary = "Create a new department")
    public ResponseEntity<ApiResponse<Department>> createDepartment(
            @Valid @RequestBody DepartmentRequest dto,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        if (departmentRepository.existsByNameAndTenantId(dto.getName(), tenantId)) {
            throw new DuplicateResourceException("Department with this name already exists");
        }

        Department dept = Department.builder()
                .tenant(user.getTenant())
                .name(dto.getName())
                .description(dto.getDescription())
                .budgetLimit(dto.getBudgetLimit() != null ? dto.getBudgetLimit() : BigDecimal.ZERO)
                .monthlyBudget(BigDecimal.ZERO)
                .currentSpend(BigDecimal.ZERO)
                .isActive(true)
                .build();

        Department saved = departmentRepository.save(dept);

        auditService.logResourceEvent(tenantId, user.getId(), AuditEventType.DEPARTMENT_CREATED,
                "Department", saved.getId().toString(), "Created department: " + saved.getName(), Map.of());

        return ResponseEntity.status(201).body(ApiResponse.success(saved));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'DEPARTMENT_UPDATE')")
    @Operation(summary = "Update department details and budget")
    public ResponseEntity<ApiResponse<Department>> updateDepartment(
            @PathVariable UUID id,
            @Valid @RequestBody DepartmentRequest dto,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        Department existing = departmentRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Department", id.toString()));

        if (!existing.getName().equals(dto.getName()) &&
                departmentRepository.existsByNameAndTenantId(dto.getName(), tenantId)) {
            throw new DuplicateResourceException("Department with this name already exists");
        }

        existing.setName(dto.getName());
        existing.setDescription(dto.getDescription());
        if (dto.getBudgetLimit() != null) {
            existing.setBudgetLimit(dto.getBudgetLimit());
        }

        Department saved = departmentRepository.save(existing);

        auditService.logResourceEvent(tenantId, user.getId(), AuditEventType.DEPARTMENT_UPDATED,
                "Department", saved.getId().toString(), "Updated department: " + saved.getName(), Map.of());

        return ResponseEntity.ok(ApiResponse.success(saved));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'DEPARTMENT_DELETE')")
    @Operation(summary = "Delete a department")
    public ResponseEntity<ApiResponse<Void>> deleteDepartment(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest request) {

        UUID tenantId = (UUID) request.getAttribute("tenantId");
        User user = (User) authentication.getPrincipal();

        Department existing = departmentRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Department", id.toString()));

        departmentRepository.delete(existing);

        auditService.logResourceEvent(tenantId, user.getId(), AuditEventType.DEPARTMENT_DELETED,
                "Department", id.toString(), "Deleted department: " + existing.getName(), Map.of());

        return ResponseEntity.ok(ApiResponse.success("Department deleted successfully", null));
    }
}
