package com.aegisai.backend.controller;

import com.aegisai.backend.model.Department;
import com.aegisai.backend.model.Tenant;
import com.aegisai.backend.model.UserRole;
import com.aegisai.backend.repository.DepartmentRepository;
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
@RequestMapping("/api/departments")
@CrossOrigin(origins = "*")
public class DepartmentController {

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @GetMapping
    public ResponseEntity<List<Department>> getDepartments(HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        return ResponseEntity.ok(departmentRepository.findByTenantId(tenantId));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createDepartment(@RequestBody Map<String, Object> payload, HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        String name = (String) payload.get("name");
        Double budgetLimit = Double.parseDouble(payload.get("budgetLimit").toString());

        Tenant tenant = tenantRepository.findById(tenantId).orElseThrow(() -> new RuntimeException("Tenant undefined"));

        Department dept = Department.builder()
                .id("dept_" + UUID.randomUUID().toString().substring(0, 8))
                .name(name)
                .budgetLimit(budgetLimit)
                .tenant(tenant)
                .build();

        departmentRepository.save(dept);
        return ResponseEntity.ok(dept);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FINANCE')")
    public ResponseEntity<?> updateDepartment(@PathVariable String id, @RequestBody Map<String, Object> payload, HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        Department dept = departmentRepository.findById(id).orElseThrow(() -> new RuntimeException("Dept not found"));

        if (!dept.getTenant().getId().equals(tenantId)) {
            return ResponseEntity.status(403).body(Map.of("message", "Permission Denied: Tenant boundary mismatch"));
        }

        if (payload.containsKey("name")) {
            dept.setName((String) payload.get("name"));
        }
        if (payload.containsKey("budgetLimit")) {
            dept.setBudgetLimit(Double.parseDouble(payload.get("budgetLimit").toString()));
        }

        departmentRepository.save(dept);
        return ResponseEntity.ok(dept);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteDepartment(@PathVariable String id, HttpServletRequest request) {
        String tenantId = (String) request.getAttribute("tenantId");
        Department dept = departmentRepository.findById(id).orElseThrow(() -> new RuntimeException("Dept not found"));

        if (!dept.getTenant().getId().equals(tenantId)) {
            return ResponseEntity.status(403).body(Map.of("message", "Permission Denied: Tenant boundary mismatch"));
        }

        departmentRepository.delete(dept);
        return ResponseEntity.ok(Map.of("status", "Department deleted successfully"));
    }
}
