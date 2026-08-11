package com.aegisai.backend.security;

import com.aegisai.backend.domain.entity.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.io.Serializable;

/**
 * Custom Spring Security PermissionEvaluator for permission-based method security.
 *
 * Enables usage like:
 *   @PreAuthorize("hasPermission(null, 'MANAGE_POLICIES')")
 *   @PreAuthorize("hasPermission(#deptId, 'Department', 'DEPARTMENT_UPDATE')")
 *
 * Checks if the authenticated user's role set includes a Permission with the given name.
 */
@Component
@Slf4j
public class AegisPermissionEvaluator implements PermissionEvaluator {

    @Override
    public boolean hasPermission(Authentication authentication, Object targetDomainObject, Object permission) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        String permissionName = permission.toString();

        if (authentication.getPrincipal() instanceof User user) {
            boolean granted = user.hasPermission(permissionName);
            if (!granted) {
                log.debug("Permission '{}' denied for user '{}'", permissionName, user.getEmail());
            }
            return granted;
        }

        return false;
    }

    @Override
    public boolean hasPermission(Authentication authentication, Serializable targetId,
                                  String targetType, Object permission) {
        return hasPermission(authentication, targetDomainObject(targetId, targetType), permission);
    }

    private Object targetDomainObject(Serializable targetId, String targetType) {
        // Can be extended to load and check object ownership
        // For now, return a simple object since permission check is role-based
        return new Object();
    }
}
