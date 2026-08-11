-- Performance indexes for common query patterns identified in Phase 4 audit.

-- Policy queries filter by tenant+active and sort by priority
-- Extends existing idx_policies_tenant_active (tenant_id, is_active) with priority
CREATE INDEX idx_policies_tenant_active_priority
    ON policies(tenant_id, is_active, priority);

-- Department analytics queries filter by department_id and sort by created_at
CREATE INDEX idx_telemetry_dept_created
    ON telemetry_logs(department_id, created_at DESC);

-- Budget alert lookups by department + status
CREATE INDEX idx_budget_alerts_dept_status
    ON budget_alerts(department_id, status);
