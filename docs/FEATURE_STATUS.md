# AegisAI Feature Status Audit

> Generated: 2026-08-10 | Codebase: Spring Boot 3.5 + React/Vite frontend

---

## Summary

| Status | Count |
|--------|-------|
| Working | 22 |
| Partially Working | 4 |
| Stub/Mock | 2 |
| Missing | 0 |

---

## 1. Authentication & Authorization

### 1.1 User Registration
- **Status:** WORKING
- **Backend:** `AuthController.register()` — creates Tenant + User + issues JWT + refresh token
- **Frontend:** `Register.tsx` → `POST /api/v1/auth/register`
- **Notes:** Auto-verifies email in dev mode

### 1.2 User Login
- **Status:** WORKING
- **Backend:** `AuthController.login()` — AuthenticationManager + BruteForceProtection + JWT + refresh token
- **Frontend:** `Login.tsx` → `POST /api/v1/auth/login`
- **Notes:** Includes brute-force lockout (5 attempts → 15 min lock)

### 1.3 Token Refresh
- **Status:** WORKING
- **Backend:** `AuthController.refresh()` — atomic rotation via RefreshTokenService
- **Frontend:** `src/lib/axios.ts` — auto-refresh interceptor on 401

### 1.4 Logout
- **Status:** WORKING
- **Backend:** `AuthController.logout()` — blacklists JWT + revokes refresh token
- **Frontend:** `useAuthStore.logout()` → `POST /api/v1/auth/logout`

### 1.5 JWT Authentication Filter
- **Status:** WORKING
- **Backend:** `JwtAuthFilter` — blacklist check → signature/expiry → type claim → DB cross-check
- **Notes:** jti-based, blacklists on logout, supports token type claims (ACCESS/REFRESH)

### 1.6 API Key Authentication
- **Status:** WORKING
- **Backend:** `ApiKeyAuthFilter` — validates key hash, checks active/expired, tenant cross-check
- **Frontend:** `ApiKeys.tsx` → CRUD via `/api/v1/api-keys`

### 1.7 RBAC Permission Evaluator
- **Status:** WORKING
- **Backend:** `AegisPermissionEvaluator` — checks user roles + permissions from JWT claims
- **Notes:** All controllers use `@PreAuthorize("hasPermission(null, '...')")` 

### 1.8 Password Reset
- **Status:** STUB
- **Backend:** `AuthController.forgot-password` / `reset-password` — endpoints exist but use placeholder implementation
- **Notes:** No email sending configured (SMTP placeholder)

---

## 2. AI Gateway

### 2.1 Chat Request Processing
- **Status:** WORKING
- **Backend:** `GatewayController.chat()` → `GatewayService.processRequest()` full pipeline
- **Frontend:** `Gateway.tsx` → `POST /api/v1/gateway/chat`
- **Notes:** Response now in OpenAI-compatible format (`choices`, `usage`, `aegis_metadata`)

### 2.2 Prompt Scanning Pipeline
- **Status:** WORKING
- **Backend:** `PromptScannerPipeline` — SecretScanner, PiiScanner, PromptInjectionScanner, ToxicityScanner
- **Notes:** Real regex/scoring-based detection, returns action (ALLOW/WARN/MASK/BLOCK)

### 2.3 Policy Evaluation
- **Status:** WORKING
- **Backend:** `GatewayService` — loads active policies by tenant, evaluates scanner results
- **Notes:** Supports per-category rules (SECRET_SCAN, PII_SCAN, PROMPT_INJECTION, TOXICITY, MODEL_BLOCKLIST, KEYWORD_FILTER, CUSTOM)

### 2.4 LLM Provider Routing
- **Status:** WORKING
- **Backend:** `LlmRouter` → OpenAI, Gemini, Anthropic, Ollama adapters
- **Notes:** All adapters make real WebClient HTTP calls, calculate cost, parse response

### 2.5 Streaming Support
- **Status:** PARTIAL
- **Backend:** `GatewayService.processStreamRequest()` — exists, returns `Flux<String>`
- **Frontend:** Not implemented (non-streaming only)
- **Notes:** Backend ready but no SSE endpoint exposed in controller

### 2.6 Budget Enforcement
- **Status:** WORKING
- **Backend:** `GatewayService.checkBudgetExhausted()` + `updateDepartmentSpendAtomic()`
- **Notes:** Atomic spend increment, budget alerts at 50/80/95/100% thresholds

---

## 3. Security Scanners

### 3.1 Secret Scanner
- **Status:** WORKING
- **Backend:** `SecretScanner` — detects AWS keys, GitHub tokens, API keys, etc.
- **Notes:** Real regex patterns, confidence scoring

### 3.2 PII Scanner
- **Status:** WORKING
- **Backend:** `PiiScanner` — detects credit cards, SSNs, emails, phone numbers, etc.
- **Notes:** Real regex patterns, confidence scoring

### 3.3 Prompt Injection Scanner
- **Status:** WORKING
- **Backend:** `PromptInjectionScanner` — detects injection attempts via pattern matching
- **Notes:** Weighted scoring system

### 3.4 Toxicity Scanner
- **Status:** WORKING
- **Backend:** `ToxicityScanner` — keyword-based toxicity detection
- **Notes:** Matches against toxicity word lists

---

## 4. Policies Management

### 4.1 Policy CRUD
- **Status:** WORKING
- **Backend:** `PolicyController` — GET/POST/PUT/DELETE/PATCH toggle
- **Frontend:** `Policies.tsx` — list, toggle, delete
- **Notes:** Fixed `isActive` field mapping, `category` field, `rules` as JSON arrays

### 4.2 Policy Toggle
- **Status:** WORKING
- **Backend:** `PATCH /{id}/toggle`
- **Frontend:** Fixed to use `PATCH` instead of `PUT`

---

## 5. Departments & Budgets

### 5.1 Department CRUD
- **Status:** WORKING
- **Backend:** `DepartmentController` — GET (list), GET /{id}, POST, PUT, DELETE
- **Frontend:** `Departments.tsx` — list with spend tracking, create, delete
- **Notes:** Added missing GET /{id} endpoint

### 5.2 Spend Tracking
- **Status:** WORKING
- **Backend:** `AnalyticsController.getSpendByDepartment()` — real query from TelemetryLog
- **Frontend:** `Departments.tsx` merges department + spend data
- **Notes:** Previously hardcoded empty, now computes real 30-day spend

### 5.3 Budget Alerts
- **Status:** WORKING
- **Backend:** `AlertController.getAlerts()` — real DB query for active alerts
- **Frontend:** `Dashboard.tsx` displays alerts
- **Notes:** Alerts auto-created when spend exceeds thresholds

---

## 6. Telemetry & Analytics

### 6.1 Telemetry Logging
- **Status:** WORKING
- **Backend:** `GatewayService.logTelemetry()` — persists to PostgreSQL + publishes to Kafka
- **Notes:** Records provider, model, tokens, cost, latency, scan results

### 6.2 Telemetry Logs View
- **Status:** WORKING
- **Backend:** `TelemetryController.getLogs()` — paginated logs
- **Frontend:** `Telemetry.tsx` — table view with filters
- **Notes:** Fixed URL from `/telemetry` to `/telemetry/logs`

### 6.3 Dashboard Analytics
- **Status:** WORKING
- **Backend:** `AnalyticsController.getOverview()` — real aggregate queries
- **Frontend:** `Dashboard.tsx` → `GET /api/v1/analytics/overview`
- **Notes:** Returns totalSpend, activeUsers, blockedRequests, piiEvents, spendTrend

### 6.4 Telemetry Stats
- **Status:** WORKING
- **Backend:** `TelemetryController.getOverviewStats()`, `getDailyStats()`, `getModelStats()`
- **Notes:** All use real DB queries

---

## 7. Kafka Event Publishing

### 7.1 Gateway Request Events
- **Status:** WORKING
- **Backend:** `KafkaProducerService.publishGatewayEvent()` → `aegis.gateway.requests` topic
- **Notes:** Async fire-and-forget, errors caught and logged

### 7.2 Security Violation Events
- **Status:** WORKING
- **Backend:** `KafkaProducerService.publishSecurityViolation()` → `aegis.security.violations` topic

### 7.3 Audit Events
- **Status:** WORKING
- **Backend:** `KafkaProducerService.publishAuditEvent()` → `aegis.audit.events` topic

### 7.4 Budget Alert Events
- **Status:** WORKING
- **Backend:** `KafkaProducerService.publishBudgetAlert()` → `aegis.budget.alerts` topic

---

## 8. Audit Trail

### 8.1 Audit Logging
- **Status:** WORKING
- **Backend:** `AuditService` — @Async, REQUIRES_NEW transaction, persists to audit_logs
- **Notes:** All auth events, CRUD operations, policy changes are logged

### 8.2 Audit Log Persistence
- **Status:** WORKING (FIXED)
- **Backend:** Fixed PG enum mapping on `AuditLog.eventType` → `@JdbcTypeCode(SqlTypes.NAMED_ENUM)`
- **Notes:** Was broken due to PG native enum type mismatch

---

## 9. Rate Limiting

### 9.1 Redis Rate Limiter
- **Status:** WORKING
- **Backend:** `RateLimitingService` — Redis-based token bucket with Lua scripts
- **Notes:** Configurable per-endpoint limits

---

## 10. Error Handling

### 10.1 Global Exception Handler
- **Status:** WORKING (FIXED)
- **Backend:** `GlobalExceptionHandler` — handles validation, not found, duplicate, rate limit, LLM provider, auth, access denied, illegal argument, data integrity, security exceptions
- **Notes:** Added NoResourceFoundException → 404 handler (was returning 500)

### 10.2 Authentication Error Responses
- **Status:** WORKING
- **Backend:** Fixed entry point to return fixed "Authentication required" message (no raw exception leak)

---

## 11. Frontend Pages

### 11.1 Gateway Page
- **Status:** WORKING
- **Frontend:** `Gateway.tsx` — chat interface with provider/model selection, telemetry sidebar
- **Notes:** Request field mapped (`prompt` → `userMessage`), response in OpenAI format

### 11.2 Dashboard Page
- **Status:** WORKING
- **Frontend:** `Dashboard.tsx` — stat cards, security events, budget alerts
- **Notes:** Fixed API paths (`/analytics/overview`, `/telemetry/logs`)

### 11.3 Policies Page
- **Status:** WORKING
- **Frontend:** `Policies.tsx` — list with toggle, delete, type/action display
- **Notes:** Fixed interface fields (`type` → `category`, `active` → `isActive`), PATCH toggle

### 11.4 Departments Page
- **Status:** WORKING
- **Frontend:** `Departments.tsx` — cards with spend tracking, create, delete

### 11.5 Telemetry Page
- **Status:** WORKING
- **Frontend:** `Telemetry.tsx` — paginated log table
- **Notes:** Fixed URL and response format

### 11.6 API Keys Page
- **Status:** WORKING
- **Frontend:** `ApiKeys.tsx` — create, list, revoke

### 11.7 Users Page
- **Status:** PARTIAL
- **Frontend:** `Users.tsx` — list users with role display
- **Notes:** `role` field not directly on User entity (has `roles: Set<Role>`), role column shows empty

---

## Known Remaining Issues

1. **Users page role display** — User entity has `roles` (Set<Role>) but frontend expects `role` (string). Role column shows empty. Low priority.
2. **Streaming endpoint** — Backend has `processStreamRequest()` returning `Flux<String>` but no SSE controller endpoint exposed. Frontend is non-streaming only.
3. **Password reset** — Endpoints exist but use placeholder SMTP config. No email integration.
4. **LLM API keys** — Provider API keys must be configured via environment variables. No UI for managing them.
