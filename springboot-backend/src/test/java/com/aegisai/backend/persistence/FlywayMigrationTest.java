package com.aegisai.backend.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FlywayMigrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayMigrationShouldApplyAllVersions() {
        List<Map<String, Object>> migrations = jdbcTemplate.queryForList(
                "SELECT installed_rank, version, description, success " +
                "FROM flyway_schema_history ORDER BY installed_rank");

        assertThat(migrations).isNotEmpty();

        for (Map<String, Object> migration : migrations) {
            assertThat(migration.get("success"))
                    .as("Migration v%s should succeed", migration.get("version"))
                    .isEqualTo(true);
        }
    }

    @Test
    void flywayMigrationShouldHaveAllVersions() {
        List<Map<String, Object>> migrations = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history ORDER BY installed_rank");

        List<String> versions = migrations.stream()
                .map(m -> String.valueOf(m.get("version")))
                .toList();

        assertThat(versions).contains("1", "2", "3", "4", "5");
    }

    @Test
    void allCoreTablesShouldExist() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables " +
                "WHERE table_schema = 'public' ORDER BY table_name",
                String.class);

        assertThat(tables).contains(
                "tenants", "departments", "users", "roles", "permissions",
                "role_permissions", "user_roles", "department_memberships",
                "refresh_tokens", "api_keys", "policies",
                "telemetry_logs", "audit_logs", "budget_alerts",
                "billing_periods"
        );
    }

    @Test
    void allPostgresEnumTypesShouldExist() {
        List<String> enumTypes = jdbcTemplate.queryForList(
                "SELECT typname FROM pg_type WHERE typtype = 'e' ORDER BY typname",
                String.class);

        assertThat(enumTypes).contains(
                "policy_action", "policy_category", "policy_severity",
                "audit_event_type", "api_key_status", "budget_alert_status"
        );
    }

    @Test
    void performanceIndexesShouldExist() {
        List<String> indexes = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes " +
                "WHERE schemaname = 'public' AND indexname IN (" +
                "'idx_policies_tenant_active_priority', " +
                "'idx_telemetry_dept_created', " +
                "'idx_budget_alerts_dept_status'" +
                ") ORDER BY indexname",
                String.class);

        assertThat(indexes).hasSize(3);
        assertThat(indexes).contains(
                "idx_budget_alerts_dept_status",
                "idx_policies_tenant_active_priority",
                "idx_telemetry_dept_created"
        );
    }
}
