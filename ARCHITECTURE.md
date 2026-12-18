# TeamFlow — System Architecture

## 1. Architectural Style

TeamFlow is built as a **Modular Monolith** with a **React + TypeScript SPA** frontend communicating over a versioned **REST API (`/api/v1`)** backed by **PostgreSQL**.

Why a Modular Monolith:
- **Strong transactional consistency**: Cross-module operations (such as creating a task, incrementing project key sequences, logging activity, and persisting notifications) run inside single ACID database transactions.
- **Zero distributed systems overhead**: No network hops, distributed saga complexity, or eventual consistency bugs during core product delivery.
- **Clear domain boundaries**: Feature packages (`auth`, `user`, `workspace`, `project`, `task`, `comment`, `notification`, `analytics`, `activity`) enforce explicit service interfaces, DTO boundaries, and tenant-isolation checks.

---

## 2. System Architecture Diagram

```mermaid
flowchart LR
    User["User Browser (React 18 + TypeScript + Vite)"]
    Proxy["Nginx Reverse Proxy (:80 / :443)"]
    SPA["Static SPA Bundle (Nginx / Vite Dev Server :5173)"]

    subgraph Backend["Spring Boot 3.4.5 Modular Monolith (:8080)"]
        Filters["Correlation ID + Rate Limit + JWT Security Filters"]
        Controllers["REST Controllers (/api/v1/*) + OpenAPI"]
        Services["Feature Services & RBAC Policies"]
        Repos["Spring Data JPA / Hibernate Repositories"]
        Flyway["Flyway Schema Migrations"]
    end

    DB[("PostgreSQL 16\n(UUID PKs, Indexes, FKs)")]

    User -->|HTTPS / HTTP| Proxy
    Proxy -->|Static Assets| SPA
    Proxy -->|/api/*, /actuator/health| Filters
    Filters --> Controllers
    Controllers --> Services
    Services --> Repos
    Repos --> DB
    Flyway --> DB
```

---

## 3. Technology Stack & Verified Versions

### Backend (Java 21 LTS)
- **Spring Boot**: `3.4.5` (Web, Security, Data JPA, Validation, WebSocket STOMP, Mail, Scheduling, Actuator + Micrometer Prometheus)
- **PostgreSQL Driver**: Managed by Spring Boot `3.4.5` (HikariCP `TeamFlowHikariPool`)
- **Flyway**: `flyway-core` + `flyway-database-postgresql` (`V1`–`V6`)
- **MapStruct**: `1.6.3` with `lombok-mapstruct-binding` `0.2.0`
- **Lombok**: Managed by Spring Boot `3.4.5`
- **JWT**: `jjwt` `0.12.6` (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`)
- **OpenAPI / Swagger UI**: `springdoc-openapi-starter-webmvc-ui` `2.8.5` (disabled in `prod`)
- **Testing & Coverage**: JUnit 5, Mockito, MockMvc, Testcontainers (PostgreSQL), JaCoCo `0.8.12`

### Frontend (Node 22+ / TypeScript)
- **React**: `18.3.1` with **TypeScript** `5.7.2` (strict mode)
- **Build Tool**: **Vite** `6.4.6` (`manualChunks` splitting)
- **Styling & UI**: **Tailwind CSS** `3.4.x`, **shadcn/ui** (Radix Primitives + CVA + `tailwind-merge`), **Lucide React**
- **State & Data**: **TanStack Query** `v5`, **Zustand** `v5` (UI state only), **Axios**
- **Routing & Forms**: **React Router** `v7`, **React Hook Form** + **Zod**
- **Rich Interactions & UX**: `@dnd-kit/core`, `@dnd-kit/sortable`, `@stomp/stompjs`, **Recharts**, **Sonner**, **date-fns**
- **Testing & Formatting**: **Vitest** (`@vitest/coverage-v8`), **React Testing Library**, **Playwright**, **ESLint**, **Prettier**

### Database & Infrastructure
- **PostgreSQL**: `16` (`postgres:16-alpine` in Docker)
- **Reverse Proxy**: **Nginx** (`nginx:1.27-alpine`)
- **CI/CD**: GitHub Actions, Docker, Docker Compose

---

## 4. Monorepo & Module Structure

```text
teamflow-saas/
├── backend/
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/java/com/teamflow/
│       ├── TeamFlowApplication.java
│       ├── config/          # Security, CORS, OpenAPI, Web configuration
│       ├── common/          # BaseEntity, DTO envelopes, exceptions, filters, health
│       ├── auth/            # Phase 2: Registration, login, JWT, refresh tokens, reset
│       ├── user/            # Phase 2: User profile, preferences
│       ├── workspace/       # Phase 3: Workspaces, memberships, invitations, RBAC, audit logs
│       ├── project/         # Phase 4: Projects, project members, archiving, progress
│       ├── task/            # Phase 4: Tasks, subtasks, labels, search, filtering, pagination
│       ├── comment/         # Phase 6: Task comments, 1-level replies, moderation, @mentions
│       ├── notification/    # Phase 6: Persistent notifications, preferences, STOMP WebSocket, reminder scheduler
│       ├── analytics/       # Phase 6: Server-side workspace analytics & CSV report exports
│       └── activity/        # Phase 6: Chronological user-facing workspace/project/task activity feeds
├── frontend/
│   ├── package.json
│   ├── Dockerfile
│   ├── nginx.conf
│   └── src/
│       ├── components/      # ui/ (shadcn), layout/ (AppShell), common/ (ErrorBoundary)
│       ├── features/        # Feature modules matching backend capabilities
│       ├── hooks/           # Shared React hooks (useTheme light/dark/system)
│       ├── lib/             # API client, validation schemas, utilities
│       ├── stores/          # Zustand client UI preferences (uiStore)
│       ├── styles/          # Tailwind & CSS design tokens (light/dark themes)
│       └── types/           # Shared TypeScript API contracts
├── docs/screenshots/        # Phase 5 responsive & theme verification captures
├── DESIGN_SYSTEM.md         # Design tokens, typography, accessibility & breakpoints
├── FRONTEND_ARCHITECTURE.md # Code-split routing, optimistic Kanban, state boundaries
├── nginx/                   # Production reverse proxy configuration
├── docker-compose.yml
├── .env.example
└── docs (*.md)
```

---

## 5. Cross-Cutting Architectural Standards

1. **Strict Layering**: `Controller -> Service -> Repository`. Controllers never inject repositories or return JPA entities.
2. **Constructor Injection**: All Spring beans use constructor injection (`@RequiredArgsConstructor` or explicit constructors).
3. **Request Correlation**: `RequestCorrelationFilter` assigns/propagates `X-Correlation-ID` across every request and MDC log entry.
4. **Centralized Error Handling**: `GlobalExceptionHandler` normalizes validation, security, optimistic locking (`409 Conflict`), not-found (`404`), and unexpected errors into a consistent `ErrorResponse` payload.
5. **Tenant Isolation**: Every workspace-scoped query (including dashboard metrics and Kanban card ordering) and composite foreign key enforces strict workspace boundaries.
6. **Zero Hardcoded Secrets**: All credentials, JWT signing keys, and origins are injected through environment variables (`application*.yml` + `.env`).
7. **Frontend Lazy Code-Splitting**: Routes are code-split via `React.lazy` and `Suspense` skeletons (see [FRONTEND_ARCHITECTURE.md](./FRONTEND_ARCHITECTURE.md)).

---

## 6. Architecture & Workflow Diagrams (12 Core Views)

### 6.1 Production Deployment & TLS Network Topology
```mermaid
flowchart TB
    Client["Client Browser"] -->|HTTPS :443 TLS 1.2/1.3| Nginx["Nginx Ingress (nginx.prod.conf)\nHSTS + CSP + Gzip + Edge Blocks"]
    Client -->|HTTP :80| Redirect["301 Redirect to HTTPS"]
    Redirect --> Nginx
    subgraph EdgeNet["Docker Bridge: teamflow-edge"]
        Nginx -->|"/"| FE["Non-Root Frontend Container\n(nginx-unprivileged :8080)"]
        Nginx -->|"/api/* & /ws"| BE["Non-Root Spring Boot Container\n(teamflow :8080, prod profile)"]
    end
    subgraph InternalNet["Private Bridge: teamflow-internal (internal: true)"]
        BE -->|JDBC HikariCP| PG[("PostgreSQL 16\nNo Public Ports")]
    end
```

### 6.2 Authentication & Login Sequence
```mermaid
sequenceDiagram
    actor U as User
    participant FE as React SPA
    participant RL as RateLimitService
    participant Auth as AuthService
    participant DB as PostgreSQL

    U->>FE: Submit email + password
    FE->>Auth: POST /api/v1/auth/login
    Auth->>RL: checkLoginLimit(clientIp)
    RL-->>Auth: Allowed (or 429)
    Auth->>DB: Load user + verify BCrypt(12)
    Auth->>DB: Store SHA-256 refresh token session
    Auth-->>FE: 200 JSON {accessToken (15m), user} + Set-Cookie: HttpOnly refreshToken
    FE->>FE: Store accessToken in memory (Zustand)
```

### 6.3 Refresh Token Rotation & Replay Detection
```mermaid
sequenceDiagram
    participant FE as Axios Interceptor
    participant Auth as AuthController / RefreshTokenService
    participant DB as refresh_tokens

    FE->>Auth: POST /api/v1/auth/refresh (HttpOnly cookie)
    Auth->>DB: Lookup SHA-256(token)
    alt Token valid & unrevoked
        Auth->>DB: Mark old token revoked + replacedByTokenId
        Auth->>DB: Issue new rotated refresh token
        Auth-->>FE: 200 new accessToken + new Set-Cookie
    else Token already revoked (Replay Attack!)
        Auth->>DB: Revoke entire user session family
        Auth-->>FE: 401 UNAUTHORIZED + clear cookie
    end
```

### 6.4 Multi-Tenant RBAC & Isolation Flow
```mermaid
flowchart TD
    Req["Incoming Request (/api/v1/workspaces/{id}/... or /tasks/{id})"] --> JWT["JwtAuthenticationFilter\nResolve AuthenticatedUser"]
    JWT --> Resolve["Service resolves entity & parent workspaceId from DB"]
    Resolve --> Authz["WorkspaceAuthorizationService.requirePermission(wsId, userId, perm)"]
    Authz --> Member{"Active WorkspaceMember?"}
    Member -- No --> Deny["403 Forbidden (No cross-tenant leak)"]
    Member -- Yes --> Matrix{"Role satisfies Permission?"}
    Matrix -- No --> Deny
    Matrix -- Yes --> Exec["Execute ACID Transaction & Audit/Activity"]
```

### 6.5 Core Multi-Tenant Entity Relationships (Summary)
```mermaid
erDiagram
    users ||--o{ workspace_members : joins
    workspaces ||--o{ workspace_members : has
    workspaces ||--o{ projects : owns
    projects ||--o{ tasks : contains
    projects ||--o{ project_milestones : tracks
    tasks ||--o{ subtasks : breaks_down
    tasks ||--o{ task_comments : discusses
    tasks ||--o{ task_watchers : notifies
    users ||--o{ notifications : receives
    workspaces ||--o{ activity_events : records
```

### 6.6 Interactive Kanban Optimistic Ordering Sequence
```mermaid
sequenceDiagram
    actor U as Member
    participant UI as KanbanBoardView (dnd-kit)
    participant API as TaskController / TaskService
    participant DB as PostgreSQL tasks

    U->>UI: Drag task to target column & index
    UI->>UI: Optimistically move card & snapshot cache
    UI->>API: PATCH /api/v1/tasks/{id}/move {targetStatus, targetIndex, version}
    API->>DB: Verify RBAC + Lock/Load column ordering + Compute midpoint position
    alt Success
        DB-->>API: Persist updated status, position, completedAt
        API-->>UI: 200 Updated TaskResponse
    else 403 / 409 Optimistic Conflict
        API-->>UI: 4xx ErrorResponse
        UI->>UI: Rollback React Query cache + show toast
    end
```

### 6.7 Task Lifecycle State Machine
```mermaid
stateDiagram-v2
    [*] --> TODO : Created
    TODO --> IN_PROGRESS : Work Started
    IN_PROGRESS --> IN_REVIEW : Ready for Review
    IN_REVIEW --> IN_PROGRESS : Changes Requested
    IN_REVIEW --> DONE : Approved (sets completedAt)
    TODO --> DONE : Fast-track Complete (sets completedAt)
    DONE --> IN_PROGRESS : Reopened (clears completedAt)
```

### 6.8 Real-Time WebSocket STOMP Notification Pipeline
```mermaid
sequenceDiagram
    participant Service as Business Service (@Transactional)
    participant DB as PostgreSQL notifications
    participant Sync as TransactionSynchronization.afterCommit
    participant STOMP as StompAuthChannelInterceptor + Broker
    participant Client as React useRealtimeNotifications

    Service->>DB: Persist Notification (honoring preferences + dedupe)
    Service->>Sync: Register afterCommit hook
    DB-->>Service: Commit OK
    Sync->>STOMP: convertAndSendToUser(userId, /queue/notifications)
    STOMP->>Client: Push NotificationResponse frame
    Client->>Client: Prepend to cache & increment unread badge
```

### 6.9 Task Comment & `@Mention` Resolution Flow
```mermaid
flowchart LR
    Input["User types @ in MentionComposer"] --> Filter["Filter workspace members locally"]
    Filter --> Token["Insert stable token @[Name](uuid)"]
    Token --> Submit["POST /api/v1/tasks/{id}/comments"]
    Submit --> Validate["MentionSanitizer + WorkspaceMember check"]
    Validate --> Save["Persist task_comments + comment_mentions"]
    Save --> Notify["Trigger USER_MENTIONED notifications (skip author)"]
```

### 6.10 Scheduled Deadline Reminder Idempotency
```mermaid
flowchart TD
    Cron["DeadlineReminderScheduler (@Scheduled)"] --> Query["Find open assigned tasks due <= UTC+8d"]
    Query --> Loop["Compute userToday in assignee.timezone"]
    Loop --> Claim["INSERT INTO notification_delivery_records ... ON CONFLICT DO NOTHING"]
    Claim --> Check{"claimed == 1?"}
    Check -- "0 (Other Pod Claimed)" --> Skip["Skip without duplicate"]
    Check -- "1 (Won Claim)" --> Push["Persist Notification + STOMP Push + Micrometer Counter"]
```

### 6.11 Server-Side Analytics & Formula-Safe CSV Pipeline
```mermaid
flowchart LR
    Filter["AnalyticsFilter (workspaceId, dates, project, assignee, status, priority)"] --> Spec["JpaSpecification / Aggregate Queries"]
    Spec --> KPI["KPIs, Trends, Workload, Project Progress"]
    KPI --> UI["Recharts Visualizations"]
    Spec --> Csv["CsvExportService: Neutralize =,+,-,@ prefixes"]
    Csv --> Download["Stream text/csv attachment"]
```

### 6.12 GitHub Actions CI/CD Pipeline
```mermaid
flowchart LR
    Push["Push / PR (main, develop)"] --> BE["Backend: mvn verify + jacoco:report"]
    Push --> FE["Frontend: lint + prettier + vitest coverage + build + npm audit"]
    Push --> Sec["Security: Gitleaks + Trivy FS scan"]
    BE --> E2E["Docker Builds + Live PostgreSQL Playwright E2E"]
    FE --> E2E
    E2E -->|"Manual Release Tag (workflow_dispatch)"| CD["Push Immutable GHCR Images -> Staging / Prod Gate"]
```
