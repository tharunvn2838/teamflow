# TeamFlow — Enterprise Collaborative Task & Project Management SaaS

> **Enterprise-grade collaborative project management platform built with Spring Boot, React, PostgreSQL and Docker.**

**TeamFlow (`v1.0.0`)** is a multi-tenant collaborative task and project management application built as a **Java 21 + Spring Boot 3.5.16 Modular Monolith** paired with a **React 18 + TypeScript + Tailwind CSS + shadcn/ui** SPA and **PostgreSQL 16**.

> **Status:** **`READY FOR DEPLOYMENT` (`v1.0.0`)** — All 7 Development Phases, Docker Compose Stack, PostgreSQL Testcontainers Integration Suites, Containerized Multi-User Playwright E2E, Coverage Targets (`87.82%` BE / `95.73%` Auth / `80.1%` FE), Container/FS/Secret Security Scans & Auth Benchmarks Verified Cleanly.

---

## Visual Walkthrough

| Dashboard (Light — 1440x900) | Kanban Board (Dark — 1280x800) |
|---|---|
| ![Dashboard Light](./docs/screenshots/01-dashboard-light-1440x900.png) | ![Kanban Dark](./docs/screenshots/04-kanban-board-dark-1280x800.png) |
| **Analytics Dashboard (Light)** | **Task Comments & @Mentions** |
| ![Analytics Light](./docs/screenshots/16-analytics-dashboard-light.png) | ![Comments Mentions](./docs/screenshots/11-task-comments-mentions-light.png) |
| **Task Detail Drawer (Dark)** | **Responsive Mobile Navigation (390x844)** |
| ![Task Drawer Dark](./docs/screenshots/06-task-detail-drawer-dark-1440x900.png) | ![Mobile Nav](./docs/screenshots/10-mobile-nav-390x844.png) |
| **Calendar Month View** | **Project Overview & Milestones** |
| ![Calendar Light](./docs/screenshots/14-calendar-month-light.png) | ![Project Overview](./docs/screenshots/24-project-overview-milestones-light.png) |

Additional responsive captures (`1920x1080`, `768x1024`, `390x844` mobile, light/dark auth, workspaces, notifications, activity, and settings) are stored in [docs/screenshots/](./docs/screenshots/).

---

## Core Capabilities

- **Authentication & Security:** User registration, BCrypt cost-12 password hashing, email verification, forgot/reset password, 15-minute in-memory JWT access tokens, rotating `HttpOnly` refresh-token cookies with reuse detection, active session management, and sliding-window rate limiting.
- **Multi-Tenant Workspaces & RBAC:** Isolated tenant workspaces with `OWNER`, `ADMIN`, `MEMBER`, and `VIEWER` role enforcement on every backend endpoint, secure token invitations, ownership transfer, and immutable security audit logs.
- **Projects, Tasks & Kanban:** Workspace-scoped projects (`KEY-N` atomic task keys), task CRUD, labels, ordered subtasks, server-side search/filter/sort/pagination, and an interactive `@dnd-kit` Kanban board with floating-point card ordering and optimistic UI rollback.
- **Collaboration & Real-Time Notifications:** Threaded comments (1-level replies), UUID-backed `@mentions` with XSS-safe Markdown rendering (`SafeMarkdown`), task watchers, chronological activity timelines, Spring WebSocket STOMP pushes (`/user/queue/notifications`), notification preferences, and a multi-instance safe `DeadlineReminderScheduler`.
- **Calendar, Milestones & Analytics:** Month/Week/Agenda calendar with timezone-safe dates, project milestones, Recharts KPI/trend/workload dashboards backed by PostgreSQL queries, and formula-safe CSV report exports.
- **Production Readiness:** Micrometer/Prometheus metrics, Kubernetes readiness/liveness probes, HikariCP pool tuning, CSP/HSTS Nginx TLS ingress (`nginx/nginx.prod.conf`), non-root Dockerfiles, GitHub Actions CI/CD, and verified PostgreSQL backup/restore procedures.

---

## Technology Stack

| Layer | Stack |
|---|---|
| **Backend** | Java 21 LTS, Spring Boot 3.5.16 (Web, Security, Data JPA, Validation, WebSocket STOMP, Mail, Scheduling, Actuator + Micrometer Prometheus), Flyway, MapStruct 1.6.3, JJWT 0.12.6, SpringDoc OpenAPI 2.8.x, JaCoCo 0.8.12 |
| **Frontend** | React 18.3, TypeScript 5.7, Vite 6.4 (`manualChunks`), Tailwind CSS 3.4, shadcn/ui (Radix), TanStack Query v5, Zustand v5, React Router v7, React Hook Form + Zod v4, `@dnd-kit`, `@stomp/stompjs`, Recharts, `date-fns`, Axios, Lucide React, Sonner |
| **Testing & Quality** | JUnit 5, Mockito, MockMvc, Testcontainers, Vitest (`@vitest/coverage-v8`), React Testing Library, Playwright E2E, ESLint, Prettier |
| **Database & DevOps** | PostgreSQL 16 (`V1`–`V6` Flyway migrations), Docker, Docker Compose (`dev` + `prod`), Nginx (`nginx.conf` + TLS `nginx.prod.conf`), GitHub Actions CI/CD & Dependabot |

---

## Quick Start

### Option 1: Local Development with Sample Demo Dataset (`demo` profile)

1. Ensure PostgreSQL 16 is running with database `teamflow` (`127.0.0.1:5432` or custom `DB_PORT`).
2. Copy environment configuration and customize credentials:
   ```bash
   cp .env.example .env
   ```
3. Start the Spring Boot backend with `dev,demo` profiles (automatically runs Flyway `V1`–`V6` and seeds an idempotent sample workspace `acme-product-engineering`):
   ```bash
   cd backend
   mvn spring-boot:run -Dspring-boot.run.profiles=dev,demo
   ```
4. Start the React frontend:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
5. Open `http://localhost:5173`. Demo accounts (active **only** when `demo` profile is enabled; password defaults to `${DEMO_SEED_PASSWORD:DemoFlow!2026}`):
   - **Owner:** `alex.rivera@teamflow.demo`
   - **Admin:** `priya.nair@teamflow.demo`
   - **Member:** `sam.chen@teamflow.demo`
   - **Viewer:** `dana.reed@teamflow.demo`

### Option 2: Docker Compose

- **Local stack:** `docker compose up --build` (serves at `http://localhost`)
- **Production TLS stack:** See [DEPLOYMENT.md](./DEPLOYMENT.md) for `docker-compose.prod.yml` + `nginx/nginx.prod.conf`.

---

## Verified Quality & Performance Snapshot

- **Backend Automated Tests & Coverage:** **`90 / 90` passing** (`mvn -B clean verify jacoco:report`: `86` unit/`@WebMvcTest` + `4` Testcontainers `*PostgresIT` suites); JaCoCo **`87.82%` overall line coverage** (**`95.73%` `com.teamflow.auth`**, `100%` `JwtService`, `100%` `WorkspaceAuthorizationService`, `98.06%` `AuthService`).
- **Frontend Tests, Lint & Build:** `14 / 14` suites, `54 / 54` Vitest tests passing (**`80.1%` line coverage**), ESLint `0` errors, Vite build (`269.32 kB` / `79.00 kB` gzip entry JS) with zero `>500 kB` warnings.
- **Security Scans & Upstream Advisory Note:** `npm audit` **`0` vulnerabilities**, `trivy image` **`0` OS CVEs & `0` secrets** across backend (`alpine 3.24.4`) and frontend (`alpine 3.21.3`) images, `trivy fs` **`0` frontend CVEs / `0` Dockerfile misconfigurations**, and `gitleaks dir` **`0` leaks**. Two upstream `org.springframework:spring-webmvc 6.2.19` advisories (`CVE-2026-47884` `XsltView` RCE and `CVE-2026-47890` view-based SSE corruption — OSS fix requires Spring Boot `4.0.x` major migration) were verified non-applicable (zero `XsltView` or `SseEmitter` usage in TeamFlow) and scoped specifically in [`.trivyignore`](./.trivyignore) so CI security gates continue failing (`exit-code: '1'`) on any unrelated HIGH/CRITICAL findings (details in [SECURITY_AUDIT.md](./SECURITY_AUDIT.md)).
- **Load Benchmark:** `132.11 RPS` @ 10 VUs & **`244.26 RPS` @ 50 VUs** (`0%` error rate); 50-VU `POST /auth/login` P95 improved **`7,075.82 ms -> 1,633.86 ms` (-76.9%)** while keeping `BCrypt(12)`, and concurrent `/workspaces` P95 dropped **`2,777.34 ms -> 172.76 ms` (-93.8%)** (details in [PERFORMANCE_REPORT.md](./PERFORMANCE_REPORT.md)).
- **Docker & End-to-End Verification:** 4-container Docker Compose stack verified end-to-end (`postgres`, `backend`, `frontend`, `nginx`), Flyway `V1`–`V6` clean migration (`24` tables), live STOMP WebSocket delivery over `/ws`, container restart persistence, `nginx.prod.conf` (`nginx -t`), and Playwright 14-workflow multi-user E2E passing (`1 / 1` in `18.7s`) directly against the live Dockerized Nginx stack; full report in [FINAL_VERIFICATION_REPORT.md](./FINAL_VERIFICATION_REPORT.md).

---

## Documentation Index

| Document | Purpose |
|---|---|
| [ARCHITECTURE.md](./ARCHITECTURE.md) | Modular monolith design & **13 Mermaid diagrams** |
| [DATABASE_DESIGN.md](./DATABASE_DESIGN.md) | 24-table schema, Flyway `V1`–`V6` & ER diagram |
| [API_DOCUMENTATION.md](./API_DOCUMENTATION.md) | REST v1 endpoints, DTOs & OpenAPI guide |
| [docs/openapi.json](./docs/openapi.json) & [Postman Collection](./docs/TeamFlow.postman_collection.json) | Machine-readable OpenAPI 3 spec & importable Postman collection |
| [SECURITY.md](./SECURITY.md) & [SECURITY_AUDIT.md](./SECURITY_AUDIT.md) | Security architecture, OWASP verification & dependency scan |
| [PERFORMANCE_REPORT.md](./PERFORMANCE_REPORT.md) | 10/50-VU load benchmark, `EXPLAIN ANALYZE` & bundle split metrics |
| [DEPLOYMENT.md](./DEPLOYMENT.md) | Prod Docker, TLS Nginx, backups/restore & hosting comparison |
| [TESTING.md](./TESTING.md) | Unit, WebMvc, Testcontainers, Vitest coverage & Playwright E2E |
| [FINAL_VERIFICATION_REPORT.md](./FINAL_VERIFICATION_REPORT.md) | Final release readiness verdict & before/after engineering metrics |
| [PRODUCTION_READINESS_AUDIT.md](./PRODUCTION_READINESS_AUDIT.md) | Phase 7 P0–P3 audit & remediation ledger |
| [INTERVIEW_GUIDE.md](./INTERVIEW_GUIDE.md) | Elevator pitches, architecture Q&A, resume bullets & demo script |
| [DEVELOPMENT_PROGRESS.md](./DEVELOPMENT_PROGRESS.md) & [FINAL_PROJECT_REPORT.md](./FINAL_PROJECT_REPORT.md) | Phase 1–7 completion log & final release report |
| [CONTRIBUTING.md](./CONTRIBUTING.md), [CHANGELOG.md](./CHANGELOG.md), [LICENSE](./LICENSE) | Contributor guide, release notes & MIT License |

---

## License

Licensed under the [MIT License](./LICENSE).
#   t e a m f l o w  
 