-- ============================================================
-- AegisAI V2: Seed System Permissions, Roles, and Initial Tenant
-- ============================================================

-- ============================================================
-- SYSTEM PERMISSIONS
-- ============================================================

INSERT INTO permissions (id, name, description, category) VALUES
-- Gateway Permissions
(gen_random_uuid(), 'GATEWAY_ACCESS',          'Send requests through AI gateway',                     'GATEWAY'),
(gen_random_uuid(), 'GATEWAY_VIEW_LOGS',       'View gateway request telemetry logs',                   'GATEWAY'),
(gen_random_uuid(), 'GATEWAY_MANAGE_ROUTING',  'Configure model routing rules',                         'GATEWAY'),

-- Policy Permissions
(gen_random_uuid(), 'POLICY_READ',             'View security policies',                                'POLICY'),
(gen_random_uuid(), 'POLICY_CREATE',           'Create new security policies',                          'POLICY'),
(gen_random_uuid(), 'POLICY_UPDATE',           'Update existing security policies',                     'POLICY'),
(gen_random_uuid(), 'POLICY_DELETE',           'Delete security policies',                              'POLICY'),
(gen_random_uuid(), 'POLICY_TOGGLE',           'Enable or disable security policies',                   'POLICY'),

-- User Management Permissions
(gen_random_uuid(), 'USER_READ',               'View user profiles and lists',                          'USER'),
(gen_random_uuid(), 'USER_CREATE',             'Create new user accounts',                              'USER'),
(gen_random_uuid(), 'USER_UPDATE',             'Update user profile and settings',                      'USER'),
(gen_random_uuid(), 'USER_DEACTIVATE',         'Deactivate user accounts',                              'USER'),
(gen_random_uuid(), 'USER_ASSIGN_ROLE',        'Assign or remove user roles',                           'USER'),

-- Role & Permission Management
(gen_random_uuid(), 'ROLE_READ',               'View roles and their permissions',                      'ROLE'),
(gen_random_uuid(), 'ROLE_CREATE',             'Create new roles',                                      'ROLE'),
(gen_random_uuid(), 'ROLE_UPDATE',             'Update existing roles',                                 'ROLE'),
(gen_random_uuid(), 'ROLE_DELETE',             'Delete custom roles',                                   'ROLE'),
(gen_random_uuid(), 'ROLE_MANAGE_PERMISSIONS', 'Add or remove permissions from roles',                  'ROLE'),

-- Department Permissions
(gen_random_uuid(), 'DEPARTMENT_READ',         'View departments and their members',                    'DEPARTMENT'),
(gen_random_uuid(), 'DEPARTMENT_CREATE',       'Create new departments',                                'DEPARTMENT'),
(gen_random_uuid(), 'DEPARTMENT_UPDATE',       'Update department settings',                            'DEPARTMENT'),
(gen_random_uuid(), 'DEPARTMENT_DELETE',       'Delete departments',                                    'DEPARTMENT'),
(gen_random_uuid(), 'DEPARTMENT_MANAGE_MEMBERS','Add or remove department members',                     'DEPARTMENT'),

-- Analytics Permissions
(gen_random_uuid(), 'ANALYTICS_READ',          'View analytics dashboards and reports',                 'ANALYTICS'),
(gen_random_uuid(), 'ANALYTICS_EXPORT',        'Export analytics data to CSV/JSON',                     'ANALYTICS'),

-- Budget Permissions
(gen_random_uuid(), 'BUDGET_READ',             'View budget and spending information',                   'BUDGET'),
(gen_random_uuid(), 'BUDGET_UPDATE',           'Update budget limits for departments',                   'BUDGET'),
(gen_random_uuid(), 'BUDGET_ALERT_MANAGE',     'Acknowledge and manage budget alerts',                   'BUDGET'),

-- API Key Permissions
(gen_random_uuid(), 'API_KEY_READ',            'View API keys (masked)',                                 'API_KEY'),
(gen_random_uuid(), 'API_KEY_CREATE',          'Generate new API keys',                                  'API_KEY'),
(gen_random_uuid(), 'API_KEY_REVOKE',          'Revoke API keys',                                        'API_KEY'),

-- Audit Permissions
(gen_random_uuid(), 'AUDIT_READ',              'View audit logs',                                        'AUDIT'),
(gen_random_uuid(), 'AUDIT_EXPORT',            'Export audit logs',                                      'AUDIT'),

-- Tenant Admin Permissions
(gen_random_uuid(), 'TENANT_READ',             'View tenant configuration',                              'TENANT'),
(gen_random_uuid(), 'TENANT_UPDATE',           'Update tenant settings',                                 'TENANT');

-- ============================================================
-- SYSTEM ROLES (tenant_id = NULL means system-wide/applicable to all)
-- ============================================================

-- SUPER_ADMIN: complete control
INSERT INTO roles (id, name, description, is_system, tenant_id)
VALUES (gen_random_uuid(), 'SUPER_ADMIN', 'Full system administrator with all permissions', TRUE, NULL);

-- TENANT_ADMIN: manages their own tenant
INSERT INTO roles (id, name, description, is_system, tenant_id)
VALUES (gen_random_uuid(), 'TENANT_ADMIN', 'Tenant administrator with full tenant-scoped permissions', TRUE, NULL);

-- SECURITY_AUDITOR: security and compliance focus
INSERT INTO roles (id, name, description, is_system, tenant_id)
VALUES (gen_random_uuid(), 'SECURITY_AUDITOR', 'Reviews security violations, policies, and audit logs', TRUE, NULL);

-- FINANCE_MANAGER: budget and cost management
INSERT INTO roles (id, name, description, is_system, tenant_id)
VALUES (gen_random_uuid(), 'FINANCE_MANAGER', 'Manages budgets, spending limits, and cost analytics', TRUE, NULL);

-- GATEWAY_USER: can send requests through gateway
INSERT INTO roles (id, name, description, is_system, tenant_id)
VALUES (gen_random_uuid(), 'GATEWAY_USER', 'Standard user with access to AI gateway', TRUE, NULL);

-- VIEWER: read-only access
INSERT INTO roles (id, name, description, is_system, tenant_id)
VALUES (gen_random_uuid(), 'VIEWER', 'Read-only access to dashboards and logs', TRUE, NULL);

-- ============================================================
-- ROLE-PERMISSION ASSIGNMENTS
-- ============================================================

-- SUPER_ADMIN gets ALL permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.name = 'SUPER_ADMIN';

-- TENANT_ADMIN gets all except tenant-level system settings
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.name = 'TENANT_ADMIN'
  AND p.name NOT IN ('AUDIT_EXPORT');

-- SECURITY_AUDITOR
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.name = 'SECURITY_AUDITOR'
  AND p.name IN (
      'GATEWAY_VIEW_LOGS', 'POLICY_READ', 'POLICY_CREATE', 'POLICY_UPDATE',
      'POLICY_TOGGLE', 'USER_READ', 'ROLE_READ', 'DEPARTMENT_READ',
      'ANALYTICS_READ', 'ANALYTICS_EXPORT', 'BUDGET_READ',
      'AUDIT_READ', 'AUDIT_EXPORT', 'API_KEY_READ', 'TENANT_READ'
  );

-- FINANCE_MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.name = 'FINANCE_MANAGER'
  AND p.name IN (
      'ANALYTICS_READ', 'ANALYTICS_EXPORT', 'BUDGET_READ', 'BUDGET_UPDATE',
      'BUDGET_ALERT_MANAGE', 'DEPARTMENT_READ', 'GATEWAY_VIEW_LOGS',
      'AUDIT_READ', 'TENANT_READ'
  );

-- GATEWAY_USER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.name = 'GATEWAY_USER'
  AND p.name IN (
      'GATEWAY_ACCESS', 'GATEWAY_VIEW_LOGS', 'ANALYTICS_READ',
      'API_KEY_READ', 'API_KEY_CREATE', 'DEPARTMENT_READ'
  );

-- VIEWER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.name = 'VIEWER'
  AND p.name IN (
      'GATEWAY_VIEW_LOGS', 'POLICY_READ', 'USER_READ', 'ROLE_READ',
      'DEPARTMENT_READ', 'ANALYTICS_READ', 'BUDGET_READ', 'AUDIT_READ',
      'API_KEY_READ', 'TENANT_READ'
  );
