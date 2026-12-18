# TeamFlow — Engineering Interview & Portfolio Walkthrough Guide

---

## 1. Elevator Pitches

### 30-Second Version
> "I built **TeamFlow**, a full-stack multi-tenant SaaS project and task management platform inspired by Linear and Notion using **Java 21 / Spring Boot 3.4**, **React 18 / TypeScript**, and **PostgreSQL 16**. It features stateless JWT + rotating `HttpOnly` refresh-token authentication, 4-tier workspace RBAC, a persistent `dnd-kit` Kanban board with optimistic updates, real-time WebSocket STOMP notifications with `@mentions`, a Calendar/Milestone tracker, and Recharts analytics backed by SQL aggregations and formula-safe CSV exports."

### 1-Minute Version
> "TeamFlow is an enterprise-style collaborative project management SaaS built as a modular monolith across 7 structured engineering phases. On the backend, I designed a normalized 24-table PostgreSQL schema managed via Flyway migrations (`V1`–`V6`), stateless Spring Security with BCrypt cost-12 hashing, refresh-token reuse detection, sliding-window rate limiting, and centralized server-side workspace RBAC (`OWNER`, `ADMIN`, `MEMBER`, `VIEWER`) preventing cross-tenant IDOR. On the frontend, I built a responsive dark/light SaaS UI with React Query, React Hook Form + Zod, a `Ctrl+K` global command palette, and an interactive Kanban board using floating-point positions with optimistic rollback. In Phase 6 and 7, I added `@mentions` via stable UUID tokens, Spring STOMP real-time notifications, a multi-instance-safe deadline reminder scheduler using PostgreSQL `ON CONFLICT DO NOTHING` claiming, Prometheus/Actuator observability, production TLS Nginx ingress, GitHub Actions CI/CD, and multi-user Playwright E2E verification."

### 3-Minute Technical Deep-Dive
1. **Architecture & Multi-Tenancy:** Modular monolith (`auth`, `workspace`, `project`, `task`, `comment`, `notification`, `activity`, `analytics`) enforcing strict workspace isolation in `WorkspaceAuthorizationService` rather than relying on UI visibility. Composite foreign keys (`fk_tasks_project_ws`, `fk_milestones_project_ws`) enforce tenant consistency even at the database constraint layer.
2. **Authentication & Session Security:** 15-minute access tokens live strictly in frontend memory (`useAuthStore`), paired with rotating 7-day refresh tokens delivered via `HttpOnly` cookies and stored as SHA-256 hashes. Presenting a previously rotated refresh token triggers family revocation.
3. **Concurrency & Ordering:** Project task keys (`CORE-1`, `CORE-2`) are generated atomically via pessimistic write locking on the project row; Kanban card moves use floating-point midpoint `position` updates with `LIMIT`-aware spacing and `@Version` optimistic locking on concurrent edits.
4. **Collaboration & Multi-Instance Safety:** Comments support safe Markdown (pure React AST rendering—zero `dangerouslySetInnerHTML`) and `@[Name](uuid)` tokens validated against workspace members. Notifications persist to PostgreSQL before `TransactionSynchronization.afterCommit` fires STOMP pushes over authenticated `/user/queue/notifications`. Scheduled deadline reminders (`DeadlineReminderScheduler`) claim `(recipient_id, task_id, kind, date)` atomically via PostgreSQL unique constraint so horizontal replicas never duplicate alerts.
5. **Hardening & Measurement:** Verified `EXPLAIN ANALYZE` index plans, `pg_dump` -> isolated `pg_restore` disaster recovery drill, Vite `manualChunks` splitting (-60.8% entry bundle), and 10-VU / 50-VU concurrency load testing (identifying real BCrypt cost-12 CPU contention at 50 simultaneous logins).

---

## 2. Likely System Design & Engineering Q&A

1. **Why a modular monolith instead of microservices?**
   - Shared transactional boundaries (e.g., creating a task, logging `activity_events`, subscribing watchers, and persisting notifications inside one ACID PostgreSQL transaction) eliminate distributed 2PC/Saga complexity while keeping clean domain package separation ready to extract if scale demands it.
2. **How do you prevent IDOR and cross-workspace data leaks?**
   - Every service method resolves the parent workspace from the database entity and validates `WorkspaceAuthorizationService.requirePermission(workspaceId, userId, permission)` before returning data or mutating state—never trusting client-supplied workspace IDs. Database composite FKs reinforce tenant matching.
3. **Why floating-point `position` for Kanban ordering, and what happens if gaps shrink?**
   - Inserting between `1000` and `2000` sets `1500` in $O(1)$ without rewriting sibling rows; if midpoint precision narrows below threshold, `TaskService` re-normalizes column positions (`1000, 2000, ...`) inside the same transaction.
4. **How are WebSocket subscriptions secured?**
   - `StompAuthChannelInterceptor` parses and validates the JWT `Bearer` header on `CONNECT`, checks `user.isActive()`, and enforces on `SUBSCRIBE` that clients may subscribe exclusively to `/user/queue/notifications`—rejecting wildcard or cross-user topics with `AccessDeniedException`.
5. **What happens if two Spring Boot instances run the deadline reminder scheduler simultaneously?**
   - Both run `claimReminderDelivery` (`INSERT INTO notification_delivery_records ... ON CONFLICT DO NOTHING`); PostgreSQL's unique constraint guarantees exactly one instance gets `claimed == 1` per `(recipient, task, kind, user_local_date)`.
6. **How do you handle XSS in comments and CSV injection in analytics exports?**
   - Frontend `SafeMarkdown` parses Markdown into React elements without `dangerouslySetInnerHTML` and restricts URLs to `http://`, `https://`, or `/`; backend `CsvExportService` neutralizes leading `=`, `+`, `-`, `@`, `\t`, `\r` characters with a leading apostrophe (`'`) before quoting.
7. **What bottleneck did your load test reveal?**
   - While authenticated reads and writes hit `145.92 RPS` (10 VUs) and `105.95 RPS` (50 VUs, 0% errors), 50 simultaneous `POST /auth/login` requests queued on `BCrypt(12)` CPU hashing (~3.3 s avg). Rate-limiting login + scaling stateless app containers isolates login CPU load from normal workspace API traffic.

---

## 3. Portfolio Resume Bullet Points (ATS-Ready)

- **Architected and built TeamFlow**, a multi-tenant collaborative SaaS platform (**Java 21, Spring Boot 3.4, React 18, TypeScript, PostgreSQL 16, Flyway**) with stateless JWT + rotating `HttpOnly` refresh cookies, 4-tier workspace RBAC, and composite-key tenant isolation verified by 62 backend tests and multi-user Playwright E2E workflows.
- **Engineered interactive Kanban and real-time collaboration pipelines** using `dnd-kit` optimistic updates, floating-point card ordering, Spring WebSocket STOMP (`/user/queue/notifications`), UUID-backed `@mentions`, safe Markdown rendering, and a PostgreSQL-idempotent deadline reminder scheduler.
- **Hardened production readiness and observability** by implementing CSP/HSTS Nginx TLS ingress, Micrometer/Prometheus counters, non-root Docker builds, GitHub Actions CI/CD, Vite `manualChunks` (-60.8% entry JS), isolated `pg_dump`/`pg_restore` DR drills, and 50-VU concurrency benchmarking (`0%` error rate across 1,580 requests).

---

## 4. 5-Minute Live Demo Script

1. **0:00–0:45 — Auth & Architecture:** Show `/login` (`alex.rivera@teamflow.demo`), highlight in-memory JWT + `HttpOnly` refresh session in Settings -> Active Sessions, toggle Light/Dark mode.
2. **0:45–1:45 — Multi-Tenant Workspaces & RBAC:** Switch workspace via top bar (`Acme Product Engineering`), open Team Members showing `OWNER`/`ADMIN`/`MEMBER`/`VIEWER` roles and audit log.
3. **1:45–2:45 — Kanban Board & Task Drawer:** Open `Core Platform v2` Board View, drag a task across columns (showing instant optimistic update + network persistence), open `CORE-2` drawer to show subtasks, labels, watchers, and `@mention` SafeMarkdown thread.
4. **2:45–3:45 — Calendar, Milestones & Command Palette:** Hit `Ctrl+K` to jump to `/calendar`, switch Month/Week views, show overdue indicator & project milestone chips.
5. **3:45–4:30 — Analytics & CSV Export:** Navigate to `/analytics`, filter by date preset, highlight real PostgreSQL aggregations & download a formula-safe CSV report.
6. **4:30–5:00 — Production & Engineering Rigor:** Show `/api/v1/health`, `docker-compose.prod.yml` / `nginx.prod.conf`, CI workflow, and load/coverage metrics.
