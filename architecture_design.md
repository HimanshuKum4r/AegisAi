# Aegis AI Gateway - Architecture Design Document

This document outlines the High-Level Design (HLD) and Low-Level Design (LLD) for the Aegis AI Gateway, an enterprise-grade proxy platform for securing, monitoring, and managing GenAI workloads.

---

## 1. High-Level Design (HLD)

### 1.1 Architecture Overview

Aegis AI operates as a reverse proxy and security enforcement layer between enterprise applications/users and external LLM Providers (OpenAI, Anthropic, Google, Ollama). It intercepts requests, applies a chain of security scanners, tracks budgets, and forwards the cleaned request to the target model.

```mermaid
graph TD
    Client[Enterprise Applications / UI] -->|REST / SSE| LoadBalancer[Load Balancer]
    LoadBalancer --> ApiGateway[Spring Boot AI Gateway]
    
    subgraph Aegis AI Platform
        ApiGateway --> SecurityPipeline[Security Scanning Pipeline]
        SecurityPipeline --> RateLimiter[(Redis Cache)]
        SecurityPipeline --> Router[LLM Router & Fallback]
        Router --> AsyncLogger[Kafka / Audit Service]
    end
    
    subgraph Data Layer
        ApiGateway --> Postgres[(PostgreSQL 16)]
        AsyncLogger --> Postgres
    end
    
    subgraph External LLM Providers
        Router -->|HTTPS| OpenAI[OpenAI API]
        Router -->|HTTPS| Anthropic[Anthropic API]
        Router -->|HTTPS| Gemini[Google Gemini API]
        Router -->|HTTP| Ollama[Local Ollama]
    end
```

### 1.2 Core Components

1. **Frontend (React/Vite)**: A glassmorphic, responsive single-page application for administrators to manage policies, API keys, departments, and view telemetry.
2. **Gateway Service (Spring Boot)**: The core engine handling request ingestion, context enrichment, and HTTP routing.
3. **Security Pipeline**: A modular inspection engine that evaluates prompts and responses against configured policies (PII, Secrets, Injection, Toxicity).
4. **Telemetry & Audit Engine**: Asynchronous event tracking for cost calculation, latency monitoring, and compliance auditing.
5. **Data Layer**: 
   - **PostgreSQL**: Primary persistent store for configurations, policies, RBAC, and logs.
   - **Redis**: High-speed cache for rate limiting and JWT blacklisting.
   - **Kafka / Zookeeper**: Event streaming platform to decouple high-volume telemetry logging from the critical request path.

### 1.3 End-to-End Request Flow

```mermaid
sequenceDiagram
    participant App as Client App
    participant Gateway as Aegis Gateway
    participant Cache as Redis (Rate Limit)
    participant Pipeline as Scanner Pipeline
    participant LLM as External Provider
    participant DB as Postgres (Telemetry)

    App->>Gateway: POST /v1/gateway/chat (API Key / JWT)
    Gateway->>Cache: Check Rate Limits
    alt Rate Limit Exceeded
        Gateway-->>App: 429 Too Many Requests
    end
    
    Gateway->>Pipeline: Scan Request Prompt
    Pipeline-->>Gateway: PipelineResult (Allow/Block/Mask)
    
    alt Blocked by Policy
        Gateway->>DB: Log Blocked Telemetry
        Gateway-->>App: 403 Forbidden (Policy Violation)
    end
    
    Gateway->>LLM: Forward Modified/Masked Prompt
    LLM-->>Gateway: Raw AI Response
    
    Gateway->>Pipeline: Scan Output Response
    Pipeline-->>Gateway: PipelineResult
    
    Gateway->>DB: Log Request, Cost, Tokens, Latency
    Gateway->>DB: Update Department Budget
    Gateway-->>App: Final Cleaned Response
```

---

## 2. Low-Level Design (LLD)

### 2.1 Database Schema (Entity Relationship)

The schema is heavily normalized to support multi-tenancy. Every core entity belongs to a `Tenant`.

```mermaid
erDiagram
    TENANT ||--o{ USER : contains
    TENANT ||--o{ DEPARTMENT : manages
    TENANT ||--o{ POLICY : defines
    TENANT ||--o{ API_KEY : issues
    
    USER }o--o{ ROLE : assigned_to
    ROLE }o--o{ PERMISSION : grants
    
    DEPARTMENT ||--o{ API_KEY : scoped_to
    DEPARTMENT ||--o{ BUDGET_ALERT : triggers
    
    API_KEY ||--o{ TELEMETRY_LOG : authenticated_by
    USER ||--o{ TELEMETRY_LOG : requests
    
    TENANT {
        UUID id PK
        String name
        String slug
    }
    POLICY {
        UUID id PK
        String name
        Enum category
        Enum action
        JSONB rules
        Double confidence_threshold
    }
    TELEMETRY_LOG {
        UUID id PK
        String provider
        String model
        Int prompt_tokens
        Decimal cost_usd
        Enum action_taken
        Boolean has_pii
    }
```

### 2.2 Security Pipeline Design (Chain of Responsibility)

The `PromptScannerPipeline` orchestrates multiple `PromptScanner` implementations. It processes text linearly and escalates actions based on severity.

- **Interface**: `PromptScanner`
  - `String getScannerName()`
  - `ScanResult scan(String text, List<Policy> activePolicies)`
- **Implementations**:
  1. `SecretScanner`: High priority. Uses Regex. Action: MASK or BLOCK.
  2. `PiiScanner`: Uses Regex. Action: MASK or BLOCK.
  3. `PromptInjectionScanner`: Uses Weighted Pattern Scoring (DAN, Ignore Instructions). Action: WARN or BLOCK.
  4. `ToxicityScanner`: Keyword matching based on dynamic DB rules. Action: BLOCK.

**Mutation Threading**: If a scanner determines an action of `MASK`, the redacted text is passed forward to the next scanner, ensuring the LLM only ever sees the sanitized prompt.

### 2.3 LLM Provider Adapter Pattern

To abstract the differences between OpenAI, Anthropic, Gemini, and Ollama APIs, the system utilizes the Adapter pattern.

```mermaid
classDiagram
    class LlmProviderAdapter {
        <<interface>>
        +getProviderName() String
        +complete(GatewayRequest) GatewayResponse
        +stream(GatewayRequest) Flux~String~
        +supports(String) boolean
    }
    
    class OpenAIProviderAdapter {
        -calculateCost() BigDecimal
    }
    
    class AnthropicProviderAdapter {
        -buildAnthropicMessages()
    }
    
    class GeminiProviderAdapter {
        -buildGeminiContents()
    }
    
    LlmProviderAdapter <|-- OpenAIProviderAdapter
    LlmProviderAdapter <|-- AnthropicProviderAdapter
    LlmProviderAdapter <|-- GeminiProviderAdapter
    
    class LlmRouter {
        -List~LlmProviderAdapter~ adapters
        +route(GatewayRequest)
    }
    
    LlmRouter --> LlmProviderAdapter : Selects
```

### 2.4 Authentication & Authorization

Aegis AI supports dual-mode authentication via Spring Security Filter Chain:

1. **Dashboard Access (`JwtAuthFilter`)**:
   - Uses `Authorization: Bearer <JWT>`.
   - Access tokens are short-lived (15m).
   - Refresh tokens are long-lived, stored securely in Postgres (SHA-256 hash).
   - Role-Based Access Control (RBAC) enforced via `@PreAuthorize("hasPermission(...)")` method security.

2. **Programmatic Access (`ApiKeyAuthFilter`)**:
   - Uses `X-API-Key: <Token>`.
   - Keys are scoped to a specific `Tenant` and optionally a `Department`.
   - Stored in the database as a SHA-256 hash (similar to passwords) to prevent compromise if the database is leaked.

### 2.5 Rate Limiting Strategy

Implemented in `RateLimitingService` using Redis.
- **Algorithm**: Fixed Window / Sliding Window Counter using Redis `INCR` and `EXPIRE`.
- **Keyspace**: `aegis:ratelimit:apikey:<UUID>` or `aegis:ratelimit:user:<UUID>`.
- **Resilience**: The service is wrapped in a try-catch block to "fail open". If Redis goes down, traffic is allowed through to prevent a total gateway outage, prioritizing availability over strict rate enforcement.

### 2.6 Telemetry & Audit Service Isolation

To ensure that logging telemetry (e.g., token usage, cost) and audit events (e.g., policy created) does not add latency or cause transaction rollbacks on the main request thread:
- **Audit Logging**: Uses Spring `@Async` and `@Transactional(propagation = Propagation.REQUIRES_NEW)` to fire-and-forget logs into the database.
- **Telemetry Processing**: In a highly scaled environment, telemetry records are meant to be pushed to the Kafka topic (`aegis_telemetry`) where a separate consumer processes them into analytical roll-ups and updates department budgets.
