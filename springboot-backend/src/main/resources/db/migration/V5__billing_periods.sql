-- Billing periods table for monthly budget reset.
-- Tracks per-tenant billing periods with idempotent reset tracking.

CREATE TABLE billing_periods (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID         NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    year            INT          NOT NULL,
    month           INT          NOT NULL,
    period_start    TIMESTAMP    NOT NULL,
    period_end      TIMESTAMP    NOT NULL,
    is_current      BOOLEAN      NOT NULL DEFAULT TRUE,
    reset_completed BOOLEAN      NOT NULL DEFAULT FALSE,
    total_spend     DECIMAL(12,4) NOT NULL DEFAULT 0.0,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(tenant_id, year, month)
);

CREATE INDEX idx_billing_periods_tenant_current ON billing_periods(tenant_id, is_current);

-- Prevent duplicate billing periods for the same tenant+month
CREATE UNIQUE INDEX idx_billing_periods_tenant_year_month ON billing_periods(tenant_id, year, month);
