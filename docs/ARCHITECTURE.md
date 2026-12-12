# FinTrack System Architecture

FinTrack is structured as a decoupled **Spring Boot 3.4 REST API** paired with an **offline-capable React 18 Progressive Web App (PWA)**, fronted in containerized deployments by an Nginx reverse proxy and backed by **PostgreSQL 16** with **Flyway** schema migrations (`V1`–`V5`, 23 tables).

---

## 1. End-to-End System Topology

```mermaid
flowchart LR
  subgraph Client["Client Tier (Browser / Installed PWA)"]
    UI["React 18 + TypeScript<br/>Liquid Glass UI + Recharts"]
    SW["Workbox Service Worker<br/>(NetworkFirst API + Static Precache)"]
    IDB[("IndexedDB (fintrack-offline-v1)<br/>kv_cache + sync_queue")]
    OCR["Client Engines<br/>Tesseract.js OCR · Web Crypto AES-GCM · WebAuthn"]
    UI <--> SW
    UI <--> IDB
    UI <--> OCR
  end

  subgraph Edge["Edge / Reverse Proxy"]
    Nginx["Nginx 1.27 (Gzip + SPA Fallback)<br/>/api/* -> Backend · /* -> index.html"]
  end

  subgraph Backend["Spring Boot 3.4 API (:8080)"]
    RL["AuthRateLimitFilter<br/>Sliding Window (20 req/min/IP)"]
    JWT["JwtAuthenticationFilter<br/>HS256 Bearer Verification"]
    Ctrl["22 REST Controllers<br/>127 Endpoints (/api/v1/*)"]
    Svc["Service Layer (26 Services)<br/>Transactions · Safe-to-Spend · Scenarios · Reports"]
    Sched["Spring Scheduler (5 Cron Jobs)<br/>Guest Cleanup · Recurring · Bills · Reports · Digests"]
    Exp["Export & Mail Engines<br/>OpenPDF · Apache POI · OpenCSV · JavaMail"]
    Repo["Spring Data JPA<br/>23 User-Scoped Repositories"]

    RL --> JWT --> Ctrl --> Svc
    Svc --> Repo
    Svc --> Exp
    Sched --> Svc
  end

  subgraph Data["Persistence & Storage"]
    PG[("PostgreSQL 16<br/>Flyway V1–V5 (23 Tables)")]
    FS[("Local / Volume Storage<br/>/app/uploads/receipts")]
  end

  subgraph CI["CI/CD & Hosting"]
    GHA["GitHub Actions<br/>Maven Verify (JaCoCo) · Vitest · Vite Build · Compose Check"]
  end

  Client -->|HTTPS / REST JSON| Nginx
  Nginx -->|/api/v1/*| RL
  Repo -->|JDBC / HikariCP| PG
  Exp -->|Multipart Receipts| FS
```

---

## 2. Authentication, JWT Refresh Rotation & Replay Detection

Access tokens are short-lived stateless JWTs (`HS256`, default 15 minutes). Refresh tokens are cryptographically opaque, stored only as SHA-256 hashes in `refresh_tokens`, and rotated on every `/api/v1/auth/refresh` call. Reusing a previously rotated token triggers immediate family revocation for that user.

```mermaid
sequenceDiagram
  autonumber
  actor U as User / Guest
  participant PWA as React PWA (Axios Interceptor)
  participant RL as AuthRateLimitFilter
  participant Auth as AuthController & AuthService
  participant DB as PostgreSQL (users / refresh_tokens)

  U->>PWA: Submit credentials or "Continue as Guest"
  PWA->>RL: POST /api/v1/auth/login (or /auth/guest?currency=INR)
  RL->>RL: Check per-IP 60s sliding window (max 20 req/min)
  alt Rate limit exceeded
    RL-->>PWA: 429 Too Many Requests (ApiError JSON)
  else Allowed
    RL->>Auth: Forward request
    Auth->>DB: Verify BCrypt(12) hash or create 24h guest + seed fixtures
    Auth->>DB: Store SHA-256(refreshToken), deviceLabel, ipAddress
    Auth-->>PWA: 200/201 { accessToken, refreshToken, user }
  end

  Note over PWA,Auth: Subsequent API calls use Bearer accessToken
  PWA->>Auth: GET /api/v1/analytics/dashboard
  Auth-->>PWA: 401 Unauthorized (access token expired)

  PWA->>PWA: Single-flight refreshPromise deduplicates concurrent 401s
  PWA->>Auth: POST /api/v1/auth/refresh { refreshToken }
  Auth->>DB: Lookup SHA-256(refreshToken)
  alt Token already revoked (Replay Theft Detected)
    Auth->>DB: Revoke all active refresh_tokens for userId
    Auth-->>PWA: 401 Unauthorized (Session cleared)
  else Valid active token
    Auth->>DB: Mark old token revoked + set replaced_by_token_hash
    Auth->>DB: Insert new hashed refresh_token
    Auth-->>PWA: 200 { newAccessToken, newRefreshToken, user }
    PWA->>Auth: Retry original request with newAccessToken
  end
```

---

## 3. Layered Backend Design

| Layer | Responsibility | Key Conventions |
| --- | --- | --- |
| **Controllers (`com.fintrack.controller`)** | HTTP routing, Bean Validation (`@Valid`), OpenAPI annotations, and HTTP status mapping. | 22 controllers exposing 127 endpoints under `/api/v1/*`; zero business logic or direct repository access. |
| **DTOs & Mappers (`dto`, `mapper`)** | Java `record` payloads with Jakarta validation constraints and MapStruct mappers (`TransactionMapper`, `CategoryMapper`, `UserMapper`). | Decouples API contracts from JPA persistence entities; prevents mass-assignment and lazy-loading leaks. |
| **Service Layer (`com.fintrack.service`)** | Transactional orchestration, domain invariants, multi-currency conversion, event-driven cache eviction (`@EventListener`), and scheduled tasks. | 26 services; `open-in-view: false` enforces explicit projection/fetch boundaries inside `@Transactional` methods. |
| **Repositories (`com.fintrack.repository`)** | Type-safe Spring Data JPA interfaces and custom `@Query` aggregations. | 23 repositories; every query takes `UUID userId` from `SecurityUtils.currentUserId()` for tenant isolation. |
| **Security & Exceptions (`security`, `exception`)** | `SecurityConfig`, `AuthRateLimitFilter`, `JwtAuthenticationFilter`, `JwtService`, `GlobalExceptionHandler`. | All exceptions normalize into `ApiError` (`timestamp`, `status`, `error`, `message`, `path`, `fieldErrors`) without stack traces. |

---

## 4. Offline-First PWA Sync Queue

```mermaid
sequenceDiagram
  autonumber
  actor U as User
  participant UI as QuickAdd / Dashboard
  participant Axios as Axios Interceptor (lib/api.ts)
  participant IDB as IndexedDB (fintrack-offline-v1)
  participant API as Spring Boot API

  U->>UI: Open app while offline
  UI->>Axios: GET /api/v1/transactions
  Axios->>API: Network request fails (no response)
  Axios->>IDB: getCache('/transactions')
  IDB-->>Axios: Cached JSON payload
  Axios-->>UI: 200 OK (Offline Cache)

  U->>UI: Save new expense offline
  UI->>Axios: POST /api/v1/transactions
  Axios->>IDB: enqueueMutation({ method: 'POST', url, body, status: 'PENDING' })
  Axios-->>UI: 202 Accepted { queuedOffline: true }

  Note over UI,API: Browser fires window 'online' event
  UI->>Axios: syncOfflineQueue()
  loop Each PENDING mutation in sync_queue
    Axios->>API: Replay POST /api/v1/transactions
    alt 2xx Success
      Axios->>IDB: removeQueuedMutation(id)
    else 4xx Conflict / Validation Error
      Axios->>IDB: markMutationConflict(item, errorMessage)
    end
  end
```

---

## 5. Canonical Financial Report Pipeline

```mermaid
flowchart LR
  Req["GET /api/v1/reports/{type}<br/>or POST /api/v1/reports/custom"] --> RS["ReportService<br/>(ConcurrentHashMap Cache +<br/>TransactionChangedEvent Eviction)"]
  RS --> Model["Canonical ReportResponse JSON<br/>Metadata · KPIs · Insights · Charts · Tables · Top Txs"]
  Model --> Web["React ReportsPage<br/>Interactive Charts + A4 Paper View"]
  Model --> PDF["ReportExportService<br/>OpenPDF + Vector Charts"]
  Model --> XLSX["ReportExportService<br/>Apache POI Multi-Sheet + Formulas"]
  Model --> CSV["ReportExportService<br/>OpenCSV Flat Export"]
  Model --> Share["ReportShare Snapshot<br/>Expiring Public Token"]
```

---

## 6. Scheduled Background Automation

| Cron Expression (UTC) | Service | Responsibility |
| --- | --- | --- |
| `0 0 * * * *` | `AuthService` | Purges expired 24-hour guest user workspaces and cascading records. |
| `0 5 0 * * *` | `RecurringRuleService` | Executes due recurring income/expense rules with `autoCreate = true` and advances `nextDueDate`. |
| `0 15 0 * * *` | `BillAndSubscriptionService` | Scans upcoming bills and creates 3-day / 1-day reminder notifications (and optional emails). |
| `0 30 7 * * *` | `ReportManagementService` | Generates and dispatches active weekly/monthly scheduled report emails. |
| `0 0 8 * * MON` | `WealthAndDigestService` | Delivers weekly Monday financial digests to the Notification Center and optional SMTP inbox. |
