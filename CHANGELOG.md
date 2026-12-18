# Changelog

All notable changes to TeamFlow are documented in this file across Phases 1–7.

## [1.0.0] - 2026-12-17 — Production Hardening & Release Verification
### Added
- **Observability & Metrics:** Added `micrometer-registry-prometheus`, Kubernetes `/actuator/health/liveness` & `/readiness` probes, HikariCP pool bounds (`TeamFlowHikariPool`, `25`/`5`), and custom `TeamFlowMetrics` counters (`teamflow.notifications.persisted`, `teamflow.notifications.realtime.dispatched`, `teamflow.reminders.sent`, `teamflow.auth.rate_limited`).
- **Reproducible Demo Seeder:** Added `@Profile("demo")` idempotent `DemoDataSeeder` (`acme-product-engineering` workspace, 4 role users, 2 projects, 8 tasks, labels, subtasks, milestones, comments, activity).
- **Production Infrastructure, Security Policy & CI/CD:** Added `docker-compose.prod.yml` (internal-only Postgres bridge), `nginx/nginx.prod.conf` (HTTPS/TLS, HSTS, strict CSP, gzip, WebSocket timeouts, blocked edge Swagger/Prometheus), hardened non-root `frontend/Dockerfile` (`nginxinc/nginx-unprivileged` + Alpine `apk upgrade --no-cache`), per-context `backend/.dockerignore` and `frontend/.dockerignore`, `.github/workflows/ci.yml`, `.github/workflows/cd.yml`, `.github/dependabot.yml`, `.gitleaks.toml`, and scoped `.trivyignore` (`CVE-2026-47884` & `CVE-2026-47890` verified non-applicable).
- **Testing & Quality (`87.82%` BE / `95.73%` Auth / `80.1%` FE):** Added JaCoCo backend coverage (`pom.xml`), `@vitest/coverage-v8` + Prettier (`.prettierrc`), `@playwright/test` 14-workflow multi-user E2E suite (`frontend/e2e/teamflow.spec.ts` passing against live Docker Nginx stack in `18.7s`), and expanded JUnit/Testcontainers (`90 / 90` passing) + Vitest (`54 / 54` passing) suites.
- **Portfolio & API Artifacts:** Added `FINAL_VERIFICATION_REPORT.md`, `PRODUCTION_READINESS_AUDIT.md`, `SECURITY_AUDIT.md`, `PERFORMANCE_REPORT.md`, `DEPLOYMENT.md`, `INTERVIEW_GUIDE.md`, `CONTRIBUTING.md`, `LICENSE` (MIT), `FINAL_PROJECT_REPORT.md`, `docs/openapi.json`, and Postman collection/environment files.

### Fixed & Optimized
- **Auth Concurrency & Pool Starvation:** Removed `@Transactional` from `AuthService.login()` (keeping `BCrypt(12)` off DB connections while `RefreshTokenService.issueNewSession()` commits atomically), improving 50-VU login P95 (`7,075.82 ms -> 1,633.86 ms`, `-76.9%`), concurrent `/workspaces` P95 (`2,777.34 ms -> 172.76 ms`, `-93.8%`), and throughput (`105.95 -> 244.26 RPS`).
- **Docker Health & Image Hardening:** Disabled blocking external SMTP health probes (`management.health.mail.enabled=false`), added IPv6 `listen [::]:8080;` + `127.0.0.1:8080` frontend healthcheck, and resolved Alpine OS CVEs (`0` OS CVEs in both container images).
- **HTTP Security Headers & Error Mapping:** Added explicit Spring Security `Content-Security-Policy`, `Referrer-Policy`, `FrameOptions`, and `X-Content-Type-Options` in `SecurityConfig.java`, disabled stacktraces/Swagger in `application-prod.yml`, and mapped `NoResourceFoundException` cleanly to HTTP `404` in `GlobalExceptionHandler.java`.
- **Frontend Routing & Bundle Splitting:** Added `/dashboard` alias and `*` catch-all route in `App.tsx`, configured `vite.config.ts` `manualChunks` (`index` chunk `606.34 kB -> 269.32 kB` / `79.00 kB` gzip, zero `>500 kB` chunks), added `preview.proxy` support, and formatted codebase with Prettier.
- **Dev CORS Support:** Added `http://127.0.0.1:5173` alongside `http://localhost:5173` in `application-dev.yml`.

## [0.6.0] - 2026-12-16 — Phase 6 Collaboration, Real-Time Notifications, Calendar & Analytics
- Task comments with 1-level threaded replies, SafeMarkdown, and UUID-backed `@mentions`.
- Persistent notifications, STOMP over WebSocket real-time delivery (`/user/queue/notifications`), notification preferences, and multi-instance safe `DeadlineReminderScheduler` (`V6`).
- Workspace/project/task activity feeds, task watchers, interactive Month/Week/Agenda calendar, project milestones, Recharts analytics dashboard, and formula-safe CSV exports.

## [0.5.0] - 2026-12-15 — Phase 5 Premium Frontend Architecture & Kanban Board
- Complete Linear/Notion-inspired design system (`DESIGN_SYSTEM.md`), light/dark/system themes, collapsible `AppShell`, personalized Dashboard, interactive `dnd-kit` Kanban board with persistent float-position ordering (`V5`) and optimistic rollback, Project Board/List/Overview views, `MyTasksPage`, and `Ctrl+K` `CommandPalette`.

## [0.4.0] - 2026-12-15 — Phase 4 Project & Task Management
- Workspace-scoped projects, sequential task keys (`KEY-N` with pessimistic project row lock), tasks CRUD, assignments, labels, ordered subtasks, server-side search/filter/sort/pagination (`V4`).

## [0.3.0] - 2026-12-15 — Phase 3 Multi-Tenant Workspaces & RBAC
- Multi-tenant workspaces, `OWNER`/`ADMIN`/`MEMBER`/`VIEWER` permission matrix, workspace audit logs, and secure SHA-256 token invitations (`V3`).

## [0.2.0] - 2026-12-14 — Phase 2 Authentication & Security
- User registration, BCrypt cost-12 hashing, stateless JWT access tokens, `HttpOnly` refresh token rotation & reuse detection, email verification, password reset, rate limiting, and active session management (`V2`).

## [0.1.0] - 2026-12-14 — Phase 1 Architecture & Foundation
- Monorepo setup, Spring Boot 3.4.5 + React 18 + Vite + Tailwind + shadcn/ui + PostgreSQL 16 + Flyway (`V1`) + Docker Compose + health endpoint verification.
