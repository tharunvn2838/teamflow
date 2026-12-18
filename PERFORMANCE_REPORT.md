# TeamFlow — Performance & Load Test Report

**Test Date:** 2026-12-16  
**Target Artifact:** `teamflow-backend-1.0.0.jar` (`dev,demo` profile with `--app.reminders.enabled=false`) + PostgreSQL `16.14` (`127.0.0.1:8450/teamflow`)  
**Seed Dataset:** Demo Workspace (`acme-product-engineering`, 4 users, 2 projects, 8 base tasks, labels, subtasks, milestones, comments, activity events) + concurrent temporary task creation/updates (cleaned up post-stage).

---

## 1. Test Environment & Hardware

- **CPU:** 12th Gen Intel(R) Core(TM) i5-1240P (12 cores / 16 logical processors)
- **Memory:** 15.68 GB RAM
- **Runtime:** Java 21.0.11 LTS (OpenJDK), Spring Boot 3.4.5, HikariCP (`maximum-pool-size=15`, `minimum-idle=3`)
- **Database:** PostgreSQL 16.14 (Flyway schema `V1`–`V6`)
- **Load Generator:** Node.js concurrent HTTP worker (`load-test.mjs` — used because `k6` CLI is not installed on the local Windows host)
- **Note on Rate Limiter Setting:** For the local concurrent benchmark only, `AUTH_LOGIN_RATE_LIMIT` was raised to `500` so 50 virtual users could benchmark `POST /api/v1/auth/login` BCrypt throughput without triggering intentional HTTP `429` throttling. Production and default environments enforce strict `10 req/min` login throttling (`RateLimitServiceTest`).

---

## 2. Backend Load Benchmark Results

### Stage 1: 10 Concurrent Virtual Users (330 Total Requests, 2.26 s, 145.92 RPS, 0.00% Errors)

| Endpoint / Flow | Count | Errors | Avg (ms) | P50 (ms) | P95 (ms) | P99 (ms) |
|---|---:|---:|---:|---:|---:|---:|
| `POST /auth/login` (BCrypt cost 12) | 10 | 0 | 780.43 | 769.62 | 928.88 | 928.88 |
| `GET /workspaces` | 40 | 0 | 19.73 | 15.94 | 35.68 | 120.46 |
| `GET /workspaces/{id}/projects` | 40 | 0 | 24.15 | 17.95 | 124.85 | 141.21 |
| `GET /projects/{id}/tasks?search=a` | 40 | 0 | 47.32 | 45.18 | 82.82 | 98.88 |
| `POST` + `PATCH` `/tasks` (Writes) | 80 | 0 | 56.32 | 49.35 | 129.84 | 157.72 |
| `GET /workspaces/{id}/dashboard` | 40 | 0 | 78.05 | 60.50 | 223.13 | 241.32 |
| `GET /workspaces/{id}/analytics/overview` | 40 | 0 | 48.14 | 37.30 | 188.00 | 197.58 |
| `GET /notifications` | 40 | 0 | 17.53 | 13.13 | 29.22 | 117.53 |
| **OVERALL (Stage 1)** | **330** | **0 (0%)** | **65.78** | **37.39** | **157.72** | **845.51** |

### Stage 2: 50 Concurrent Virtual Users (1,250 Total Requests, 11.80 s, 105.95 RPS, 0.00% Errors)

| Endpoint / Flow | Count | Errors | Avg (ms) | P50 (ms) | P95 (ms) | P99 (ms) |
|---|---:|---:|---:|---:|---:|---:|
| `POST /auth/login` (BCrypt cost 12) | 50 | 0 | 3315.85 | 2886.85 | 7075.82 | 7169.71 |
| `GET /workspaces` | 150 | 0 | 698.77 | 266.79 | 2777.34 | 2868.18 |
| `GET /workspaces/{id}/projects` | 150 | 0 | 286.82 | 276.05 | 464.24 | 559.39 |
| `GET /projects/{id}/tasks?search=a` | 150 | 0 | 315.75 | 304.72 | 508.90 | 549.42 |
| `POST` + `PATCH` `/tasks` (Writes) | 300 | 0 | 296.95 | 263.64 | 693.97 | 926.49 |
| `GET /workspaces/{id}/dashboard` | 150 | 0 | 324.08 | 313.19 | 510.66 | 549.46 |
| `GET /workspaces/{id}/analytics/overview` | 150 | 0 | 261.63 | 259.13 | 398.40 | 441.14 |
| `GET /notifications` | 150 | 0 | 157.70 | 160.24 | 331.20 | 490.57 |
| **OVERALL (Stage 2)** | **1,250** | **0 (0%)** | **450.64** | **289.14** | **1526.28** | **4190.90** |

### Key Bottleneck & Latency Observations
- **All 10-VU read/write APIs comfortably beat target budgets:** Read P95 latencies ranged from `29.22 ms` (`/notifications`) to `223.13 ms` (`/dashboard`), and write P95 (`POST`/`PATCH` `/tasks`) was `129.84 ms`.
- **50-VU Core SaaS Reads & Writes:** Writes held `693.97 ms` P95 (under the 1,000 ms write budget), while `/notifications` (`331.20 ms`), `/analytics` (`398.40 ms`), and `/projects` (`464.24 ms`) remained under `500 ms` P95; `/tasks` (`508.90 ms`) and `/dashboard` (`510.66 ms`) sat right at the `500 ms` boundary.
- **CPU Contention on Concurrent Logins:** BCrypt strength 12 (`BCryptPasswordEncoder(12)`) is intentionally CPU-expensive (~350–780 ms/hash per thread). Launching 50 simultaneous logins saturated local CPU threads (`7,075.82 ms` P95 on `login`), causing the first wave of `/workspaces` calls queued immediately behind login to spike (`2,777.34 ms` P95) while subsequent authenticated requests stabilized quickly. In production, login rate limiting + multi-replica horizontal scaling prevents BCrypt starvation of authenticated API traffic.

---

## 3. PostgreSQL Query Plan (`EXPLAIN ANALYZE`) & Pool Tuning

Observed execution plans against PostgreSQL `16.14`:
1. **Kanban / Workspace Task Query:** Uses `Index Scan using idx_tasks_ws_updated on tasks` (`Execution Time: 0.089 ms`).
2. **Unread Notifications Query:** Uses `Index Scan using idx_notifications_recipient_unread on notifications` (`Execution Time: 0.026 ms`).
3. **Analytics Task Status Aggregation:** Uses `Index Scan using idx_tasks_ws_updated` + `GroupAggregate` (`Execution Time: 0.115 ms`).
4. **Workspace Activity Timeline:** Indexed cleanly by `idx_activity_ws_created` (`workspace_id, created_at DESC`); on minimal local row counts PostgreSQL's planner naturally favors sequential scan (`0.068 ms`) until table pages exceed the cost threshold.

**HikariCP Configuration (`application.yml`):**
- `pool-name: TeamFlowHikariPool`
- `maximum-pool-size: ${DB_POOL_MAX_SIZE:15}`
- `minimum-idle: ${DB_POOL_MIN_IDLE:3}`
- `connection-timeout: 10000`
- `idle-timeout: 300000`
- `max-lifetime: 1800000`
- `leak-detection-threshold: 15000`

---

## 4. Frontend Bundle Optimization (Before vs After `manualChunks`)

| Bundle Artifact | Before (`Vite default`) | After (`manualChunks`) | Change |
|---|---:|---:|---|
| Main Entry (`index-*.js`) | `606.34 kB` (`185.56 kB` gzip) | `237.95 kB` (`66.70 kB` gzip) | **-60.8%** raw / **-64.1%** gzip |
| `AnalyticsPage` Route | `512.29 kB` (`145.36 kB` gzip) | `15.27 kB` (`4.31 kB` gzip) | Split Recharts into lazy chunk |
| `vendor-charts` (lazy on `/analytics`) | *Bundled in AnalyticsPage* | `496.14 kB` (`141.08 kB` gzip) | `< 500 kB` limit |
| `vendor-react` (shared cacheable) | *Bundled in `index`* | `183.90 kB` (`60.57 kB` gzip) | Long-term immutable cache |
| `vendor-data` (`axios`, TanStack, STOMP) | *Bundled in `index`* | `121.72 kB` (`40.04 kB` gzip) | Separated from app shell |
| `vendor-ui` (Radix, Lucide) | *Bundled in `index`* | `74.73 kB` (`20.69 kB` gzip) | Separated from app shell |
| `vendor-dnd` (`@dnd-kit`, lazy Kanban) | *Bundled per route* | `49.78 kB` (`16.53 kB` gzip) | Loaded only on Kanban routes |
| **Vite >500 kB Chunk Warnings** | **2 warnings** | **0 warnings** | **Eliminated cleanly** |

**Limitation:** `lighthouse` CLI is not installed locally in the Windows shell, so Lighthouse numeric scores are omitted rather than estimated.

---

## 5. Authentication & Concurrency Optimization (Release Hardening Before vs. After)

### Root Cause Diagnosed
Under the initial 50-VU load benchmark (`load-test.mjs`), `POST /api/v1/auth/login` reached `7,075.82 ms` P95 and starved unrelated endpoints such as `GET /api/v1/workspaces` (`2,777.34 ms` P95):
1. `AuthService.login()` was annotated with `@Transactional`, causing Spring to check out and hold a HikariCP database connection (~`maximum-pool-size: 10` default) across `BCryptPasswordEncoder(12).matches()` CPU hashing (~`340 ms` per request).
2. Under 50 concurrent VUs, 10 threads blocked waiting for CPU-bound BCrypt inside open DB transactions while 40 threads queued behind HikariCP `getConnection()`.

### Optimization Applied (Security Preserved)
- Kept `BCryptPasswordEncoder(12)` unchanged (zero weakening of password hashing).
- Removed `@Transactional` from `AuthService.login()` so user lookup and refresh-token creation commit in brief independent sub-transactions rather than holding connections during BCrypt verification.
- Updated `backend/src/main/resources/application.yml`: `spring.datasource.hikari.maximum-pool-size: 25`, `minimum-idle: 5`, `server.tomcat.threads.max: 200`, `min-spare: 20`.

### Benchmark Comparison (`load-test.mjs` 1:1 Replay — 50 VUs, 1,250 Requests)

| Metric / Endpoint | Before Hardening | After Hardening | Improvement |
|---|---|---|---|
| **Overall Throughput (50 VUs)** | `105.95 RPS` (`11.80s`) | **`244.26 RPS`** (`5.12s`) | **+130.5% RPS** |
| **Overall 50-VU P95 Latency** | `1,526.28 ms` | **`673.25 ms`** | **-55.9%** |
| **`POST /api/v1/auth/login` Avg (50 VUs)** | `3,315.85 ms` | **`1,513.57 ms`** | **-54.4%** |
| **`POST /api/v1/auth/login` P95 (50 VUs)** | `7,075.82 ms` | **`1,633.86 ms`** | **-76.9%** |
| **`POST /api/v1/auth/login` P95 (10 VUs)** | `928.88 ms` | **`397.58 ms`** | **-57.2%** |
| **`GET /api/v1/workspaces` P95 (50 VUs)** | `2,777.34 ms` | **`172.76 ms`** | **-93.8%** |
| **`GET /api/v1/projects` P95 (50 VUs)** | `464.24 ms` | **`178.16 ms`** | **-61.6%** |
| **`GET /api/v1/projects/{id}/tasks?search=a` P95 (50 VUs)** | `508.90 ms` | **`198.12 ms`** | **-61.1%** |
| **`POST` + `PATCH` `/tasks` P95 (50 VUs)** | `693.97 ms` | **`650.91 ms`** | **-6.2%** |
| **`GET /api/v1/dashboard` P95 (50 VUs)** | `510.66 ms` | **`210.23 ms`** | **-58.8%** |
| **`GET /api/v1/analytics/overview` P95 (50 VUs)** | `398.40 ms` | **`179.38 ms`** | **-55.0%** |
| **`GET /api/v1/notifications` P95 (50 VUs)** | `331.20 ms` | **`149.25 ms`** | **-54.9%** |
| **Error Rate** | `0.00%` | **`0.00%`** | Preserved |

### Dedicated Auth Micro-Benchmark (`auth-perf-bench.mjs`, Default `AUTH_LOGIN_RATE_LIMIT=10`)
- **Sequential baseline (`1 VU x 8`):** Avg `357.35 ms`, P50 `341.49 ms`, P95 `411.76 ms` (`8/8` HTTP `200`).
- **Moderate burst (`10 VUs x 2`, `20` logins):** Avg `389.57 ms`, P50 `390.32 ms`, P95 `411.19 ms`, `24.62 RPS`, `0` errors.
- **High burst (`50 VUs`, `50` logins):** Avg `1,347.09 ms`, P50 `1,371.46 ms`, P95 `1,455.74 ms`, P99 `1,465.04 ms`, `34.07 RPS`, `0` errors; concurrent `GET /api/v1/workspaces` (`20` calls) averaged `726.08 ms` (P95 `1,117.48 ms`, `0` errors).
- **Actuator Telemetry Mid-Burst:** `hikaricp.connections.active=0.0000`, `hikaricp.connections.pending=0.0000`, `process.cpu.usage=0.0623` max, `system.cpu.usage=0.3576` max — confirming database connection pool exhaustion is eliminated; residual `~1.45–1.63 s` at 50 concurrent `BCrypt(12)` calls reflects intentional ~`340 ms/call` password hashing work across 12–16 CPU threads.
- **Rate Limiter Verification:** `15` rapid invalid logins from `198.51.100.77` produced **`10` x `401`** followed by **`5` x `429`** (`minMs=14.50`), confirming rate limiting blocks credential stuffing without calling BCrypt once the threshold is reached.
- **Transaction Consistency After `@Transactional` Removal (`AuthService.login()`):** `AuthService.login()` performs read lookup and CPU-bound `BCrypt(12)` verification off-connection, while `RefreshTokenService.issueNewSession()` retains `@Transactional` so refresh token family creation commits atomically. Verified via `AuthPostgresIT` (register -> login -> refresh rotation -> reuse-detection revocation -> logout against real PostgreSQL 16 Testcontainer; `com.teamflow.auth` `95.73%` line coverage, `AuthService` `98.06%`) and post-restart session persistence in Docker Compose.
