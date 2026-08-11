-- ============================================================
-- AegisAI V3: Add USER_DELETE permission for UserController
-- ============================================================

-- Add USER_DELETE permission
INSERT INTO permissions (id, name, description, category)
SELECT gen_random_uuid(), 'USER_DELETE', 'Delete (deactivate) user accounts', 'USER'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE name = 'USER_DELETE');

-- Assign USER_DELETE to SUPER_ADMIN
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'SUPER_ADMIN'
  AND p.name = 'USER_DELETE'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

-- Assign USER_DELETE to TENANT_ADMIN
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'TENANT_ADMIN'
  AND p.name = 'USER_DELETE'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );
