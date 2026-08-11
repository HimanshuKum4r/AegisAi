# AegisAI Feature Test Matrix

> Generated: 2026-08-10 | Backend: Spring Boot 3.5 | Frontend: React/Vite

---

## Unit Tests (Automated)

| Test Class | Tests | Status | Coverage |
|------------|-------|--------|----------|
| JwtServiceTest | 5 | PASS | Token generation, validation, expiry, blacklisting, type claims |
| RefreshTokenServiceTest | 7 | PASS | Rotation, reuse detection, race condition, max sessions, cleanup |
| BruteForceProtectionServiceTest | 5 | PASS | Rate limiting, lockout, unlock, Redis failure handling |
| **Total** | **17** | **17/17 PASS** | Auth security core |

---

## Backend API Endpoint Matrix

| Method | Endpoint | Auth Required | Permission | Controller | Status |
|--------|----------|--------------|------------|------------|--------|
| POST | /api/v1/auth/register | No | — | AuthController | WORKING |
| POST | /api/v1/auth/login | No | — | AuthController | WORKING |
| POST | /api/v1/auth/refresh | No | — | AuthController | WORKING |
| POST | /api/v1/auth/logout | Yes | — | AuthController | WORKING |
| POST | /api/v1/auth/forgot-password | No | — | AuthController | STUB |
| POST | /api/v1/auth/reset-password | No | — | AuthController | STUB |
| GET | /api/v1/users | Yes | USER_READ | UserController | WORKING |
| GET | /api/v1/users/me | Yes | Authenticated | UserController | WORKING |
| PUT | /api/v1/users/{id} | Yes | USER_UPDATE | UserController | WORKING |
| DELETE | /api/v1/users/{id} | Yes | USER_DELETE | UserController | WORKING |
| GET | /api/v1/departments | Yes | DEPARTMENT_READ | DepartmentController | WORKING |
| GET | /api/v1/departments/{id} | Yes | DEPARTMENT_READ | DepartmentController | WORKING |
| POST | /api/v1/departments | Yes | DEPARTMENT_CREATE | DepartmentController | WORKING |
| PUT | /api/v1/departments/{id} | Yes | DEPARTMENT_UPDATE | DepartmentController | WORKING |
| DELETE | /api/v1/departments/{id} | Yes | DEPARTMENT_DELETE | DepartmentController | WORKING |
| GET | /api/v1/policies | Yes | POLICY_READ | PolicyController | WORKING |
| POST | /api/v1/policies | Yes | POLICY_CREATE | PolicyController | WORKING |
| PUT | /api/v1/policies/{id} | Yes | POLICY_UPDATE | PolicyController | WORKING |
| DELETE | /api/v1/policies/{id} | Yes | POLICY_DELETE | PolicyController | WORKING |
| PATCH | /api/v1/policies/{id}/toggle | Yes | POLICY_TOGGLE | PolicyController | WORKING |
| GET | /api/v1/api-keys | Yes | API_KEY_READ | ApiKeyController | WORKING |
| POST | /api/v1/api-keys | Yes | API_KEY_CREATE | ApiKeyController | WORKING |
| DELETE | /api/v1/api-keys/{id} | Yes | API_KEY_DELETE | ApiKeyController | WORKING |
| POST | /api/v1/gateway/chat | Yes | GATEWAY_ACCESS | GatewayController | WORKING |
| GET | /api/v1/telemetry/logs | Yes | GATEWAY_VIEW_LOGS | TelemetryController | WORKING |
| GET | /api/v1/telemetry/stats/overview | Yes | ANALYTICS_READ | TelemetryController | WORKING |
| GET | /api/v1/telemetry/stats/daily | Yes | ANALYTICS_READ | TelemetryController | WORKING |
| GET | /api/v1/telemetry/stats/models | Yes | ANALYTICS_READ | TelemetryController | WORKING |
| GET | /api/v1/analytics/overview | Yes | ANALYTICS_READ | AnalyticsController | WORKING |
| GET | /api/v1/analytics/spend-by-department | Yes | DEPARTMENT_READ | AnalyticsController | WORKING |
| GET | /api/v1/alerts | Yes | ANALYTICS_READ | AlertController | WORKING |
| GET | /actuator/health | No | — | Spring Actuator | WORKING |

---

## Frontend → Backend Contract Verification

| Frontend Page | API Calls | Backend Endpoint | Contract Match |
|--------------|-----------|-----------------|----------------|
| Login.tsx | POST /auth/login | POST /api/v1/auth/login | MATCH |
| Register.tsx | POST /auth/register | POST /api/v1/auth/register | MATCH |
| Dashboard.tsx | GET /analytics/overview | GET /api/v1/analytics/overview | MATCH |
| Dashboard.tsx | GET /telemetry/logs?size=100 | GET /api/v1/telemetry/logs | MATCH |
| Dashboard.tsx | GET /alerts | GET /api/v1/alerts | MATCH |
| Gateway.tsx | GET /departments | GET /api/v1/departments | MATCH |
| Gateway.tsx | POST /gateway/chat (prompt) | POST /api/v1/gateway/chat | MATCH (prompt→userMessage alias) |
| Policies.tsx | GET /policies | GET /api/v1/policies | MATCH |
| Policies.tsx | PATCH /policies/{id}/toggle | PATCH /api/v1/policies/{id}/toggle | MATCH |
| Policies.tsx | DELETE /policies/{id} | DELETE /api/v1/policies/{id} | MATCH |
| Departments.tsx | GET /departments | GET /api/v1/departments | MATCH |
| Departments.tsx | GET /analytics/spend-by-department | GET /api/v1/analytics/spend-by-department | MATCH |
| Departments.tsx | POST /departments | POST /api/v1/departments | MATCH |
| Departments.tsx | DELETE /departments/{id} | DELETE /api/v1/departments/{id} | MATCH |
| Telemetry.tsx | GET /telemetry/logs?size=200 | GET /api/v1/telemetry/logs | MATCH |
| ApiKeys.tsx | GET /api-keys | GET /api/v1/api-keys | MATCH |
| ApiKeys.tsx | POST /api-keys | POST /api/v1/api-keys | MATCH |
| ApiKeys.tsx | DELETE /api-keys/{id} | DELETE /api/v1/api-keys/{id} | MATCH |
| Users.tsx | GET /users | GET /api/v1/users | MATCH |

---

## E2E Feature Flow Verification

### Flow 1: Registration → Login → Create Department → Gateway Request
| Step | Action | Expected | Status |
|------|--------|----------|--------|
| 1 | POST /auth/register with org name + email + password | 201 + JWT + refresh token | READY |
| 2 | POST /auth/login with credentials | 200 + JWT + refresh token | READY |
| 3 | POST /departments with name + budget | 201 + department object | READY |
| 4 | GET /departments | 200 + list of departments | READY |
| 5 | POST /gateway/chat with provider + model + prompt + departmentId | 200 + OpenAI-format response | READY |

### Flow 2: Security Policy Enforcement
| Step | Action | Expected | Status |
|------|--------|----------|--------|
| 1 | POST /policies with SECRET_SCAN + BLOCK rules | 201 + policy object | READY |
| 2 | POST /gateway/chat with "My AWS key is AKIA..." | 200 + BLOCKED response | READY |
| 3 | GET /policies | Policy shows isActive=true | READY |
| 4 | PATCH /policies/{id}/toggle | Policy shows isActive=false | READY |
| 5 | POST /gateway/chat with same prompt | 200 + ALLOWED (policy off) | READY |

### Flow 3: Budget Tracking
| Step | Action | Expected | Status |
|------|--------|----------|--------|
| 1 | POST /departments with budgetLimit=0.01 | 201 | READY |
| 2 | POST /gateway/chat multiple times | Spend increments | READY |
| 3 | GET /analytics/spend-by-department | Returns spend per dept | READY |
| 4 | GET /alerts | Budget alert at threshold | READY |

### Flow 4: Telemetry & Audit
| Step | Action | Expected | Status |
|------|--------|----------|--------|
| 1 | POST /gateway/chat | TelemetryLog persisted | READY |
| 2 | GET /telemetry/logs | Paginated log entries | READY |
| 3 | GET /telemetry/stats/overview | Aggregate stats | READY |
| 4 | GET /telemetry/stats/daily | Daily breakdown | READY |
| 5 | GET /telemetry/stats/models | Per-model breakdown | READY |

### Flow 5: Error Handling
| Step | Action | Expected | Status |
|------|--------|----------|--------|
| 1 | GET /nonexistent | 404 RESOURCE_NOT_FOUND | READY (FIXED) |
| 2 | POST /auth/login with wrong password | 401 INVALID_CREDENTIALS | READY |
| 3 | POST /auth/login 6x with wrong password | 401 ACCOUNT_LOCKED | READY |
| 4 | GET /departments without auth | 401 UNAUTHORIZED | READY |
| 5 | POST /departments with duplicate name | 409 DUPLICATE_RESOURCE | READY |

---

## Regression Test Results

| Category | Tests | Result |
|----------|-------|--------|
| Unit tests (auth) | 17 | ALL PASS |
| Backend compilation | `mvn compile` | CLEAN |
| Frontend compilation | `tsc --noEmit` | CLEAN |
| Frontend build | `npm run build` | SUCCESS |
