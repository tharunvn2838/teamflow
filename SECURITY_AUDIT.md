# TeamFlow — Application Security Audit & Hardening Report (Phase 7)

**Audit Date:** 2026-12-16  
**Framework Standard:** OWASP ASVS / OWASP Top 10 (2021)

---

## 1. Security Hardening Implemented in Phase 7

1. **HTTP Security Response Headers (`SecurityConfig.java` & `nginx/nginx.prod.conf`):**
   - Backend Spring Security explicitly sets `X-Content-Type-Options: nosniff`, `X-Frame-Options: SAMEORIGIN`, `Referrer-Policy: strict-origin-when-cross-origin`, and `Content-Security-Policy`.
   - Production Nginx ingress (`nginx/nginx.prod.conf`) enforces HTTPS (`TLSv1.2`/`TLSv1.3`), HTTP-to-HTTPS `301` redirect, `Strict-Transport-Security: max-age=31536000; includeSubDomains`, strict `Content-Security-Policy` (`script-src 'self'`), and `Permissions-Policy`.
2. **Production Profile & Ingress Lockdown (`application-prod.yml`, `docker-compose.prod.yml`):**
   - `springdoc.api-docs.enabled=false` and `springdoc.swagger-ui.enabled=false` in `prod`.
   - `server.error.include-stacktrace=never`, `include-message=never`, `include-binding-errors=never`, `include-exception=false`.
   - `APP_AUTH_COOKIE_SECURE=true` default and `app.auth.dev-log-links=false` in `prod`.
   - Production Nginx (`nginx.prod.conf`) explicitly returns `404` for `/swagger-ui`, `/v3/api-docs`, `/actuator/prometheus`, and `/actuator/metrics`.
   - PostgreSQL in `docker-compose.prod.yml` is bound exclusively to the `internal: true` Docker bridge (`teamflow-internal`) with zero public port mapping.
3. **Unknown Resource Error Handling (`GlobalExceptionHandler.java`):**
   - Added explicit `@ExceptionHandler(NoResourceFoundException.class)` returning `404 NOT_FOUND` instead of falling through to generic `500` error handling.
4. **Non-Root Container Hardening (`backend/Dockerfile`, `frontend/Dockerfile`):**
   - Backend runs as dedicated non-root user `teamflow`.
   - Frontend runtime migrated from root `nginx:1.27-alpine` to `nginxinc/nginx-unprivileged:1.27-alpine` running on UID `101` port `8080`.

---

## 2. OWASP Verification Matrix

| OWASP Category | TeamFlow Control | Verification Evidence |
|---|---|---|
| **A01 Broken Access Control & IDOR** | `WorkspaceAuthorizationService` checks workspace membership & `WorkspacePermission` server-side across workspaces, projects, tasks, labels, subtasks, comments, watchers, milestones, calendar, analytics, and CSV exports. | `WorkspaceControllerTest`, `ProjectAndTaskControllerTest`, `Phase6ControllersWebMvcTest`, Playwright E2E viewer/outsider `403` tests |
| **A02 Cryptographic Failures** | `BCryptPasswordEncoder(12)`, SHA-256 hashed refresh/verification/reset/invitation tokens, mandatory >= 256-bit `JWT_SECRET` startup assertion, HTTPS + `HttpOnly` refresh cookies. | `JwtServiceTest`, `AuthServiceTest`, `RefreshTokenServiceTest` |
| **A03 Injection (SQLi, XSS, CSV)** | Parameterized Spring Data JPA/JPQL/Criteria queries (`TaskSpecifications`), pure-React `SafeMarkdown` (zero `dangerouslySetInnerHTML`, `http/https` link allowlist), `MentionSanitizer`, CSV formula prefix neutralization (`CsvExportService`). | `AnalyticsAndCsvExportTest`, `Phase7CoverageBoost.test.tsx`, Playwright E2E `<script>` safety test |
| **A05 Security Misconfiguration** | Strict explicit CORS origins (`CorsConfig`), CSP/HSTS/FrameOptions headers, `prod` Swagger/stacktrace disabled, non-root containers, Actuator metrics restricted behind auth + proxy block. | `SecurityHeadersAndMetricsTest`, `nginx.prod.conf`, `application-prod.yml` |
| **A07 Auth & Session Failures** | 15m JWT access token in memory, refresh token rotation & reuse family revocation, active session revocation, sliding-window IP/action rate limits, generic forgot-password responses. | `RateLimitServiceTest`, `RefreshTokenServiceTest`, `AuthControllerTest` |
| **WebSocket / STOMP Security** | `StompAuthChannelInterceptor` requires valid Bearer JWT on `CONNECT`, checks `user.isActive()`, and locks `SUBSCRIBE` strictly to `/user/queue/notifications`. | `NotificationAndSchedulerTest` |

---

## 3. Dependency & Secret Scanning Results

### Secret Scan (`gitleaks dir`)
- **Scope:** Full repository filesystem scan configured via `.gitleaks.toml` (ignoring only gitignored build/dependency artifacts: `backend/target/`, `frontend/node_modules/`, `frontend/dist/`, `frontend/coverage/`, `frontend/playwright-report/`, `frontend/test-results/`).
- **Command:** `gitleaks dir --no-banner --redact --verbose .`
- **Result:** Scanned `~1.78 MB`; **`0` secret leaks detected** (`exit code 0`). Note: `.git` repository is not initialized yet (`0` git commits scanned).

### Frontend Dependency Audit (`npm audit` & `trivy fs`)
- **`npm audit` (full tree including devDependencies):** **`0` vulnerabilities** (`exit code 0`) after upgrading Zod (`v4`) and Vitest/esbuild tooling to patched releases.
- **`trivy fs` on `frontend/package-lock.json`:** **`0` HIGH/CRITICAL vulnerabilities**.

### Container Image Security Scans (`trivy image` — Verified)
After adding `apk upgrade --no-cache` to both `backend/Dockerfile` and `frontend/Dockerfile` runtime stages:
- **`teamflow-verify-backend:latest` (`alpine 3.24.4`):**
  - OS packages (`alpine`): **`0` HIGH/CRITICAL vulnerabilities** (reduced from `13` HIGH), **`0` secrets**.
  - Java JAR (`app/app.jar`): **`2`** upstream `CRITICAL` advisories (`org.springframework:spring-webmvc 6.2.19`).
- **`teamflow-verify-frontend:latest` (`alpine 3.21.3`):**
  - OS packages (`alpine`): **`0` HIGH/CRITICAL vulnerabilities** (reduced from `78`: `75` HIGH, `3` CRITICAL), **`0` secrets**.

### Backend Spring MVC Advisories Investigation (`CVE-2026-47884` & `CVE-2026-47890`)
- **`backend/pom.xml` (`trivy fs --scanners vuln,misconfig --severity HIGH,CRITICAL`):** `0` Dockerfile misconfigurations across `backend/Dockerfile` and `frontend/Dockerfile`; `backend/pom.xml` reduced from `46` CVEs to `2` upstream advisories in `org.springframework:spring-webmvc 6.2.19` (transitive via Spring Boot `3.5.16`):
  - **`CVE-2026-47884` (CVSS 9.8, CWE-22):** RCE/SSRF in `XsltView` under ambiguous `/**` view mappings without explicit view names (`spring.io` / NVD).
  - **`CVE-2026-47890` (CVSS 9.8, CWE-93):** CRLF stream corruption in Server-Sent Events (SSE) using Spring MVC/WebFlux view fragment rendering.
- **Version & Patch Availability:** Spring Boot `3.5.16` (Spring Framework `6.2.19`) is the final open-source community release of the `3.5.x` line; `3.5.17` / Spring Framework `6.2.20` are Enterprise-Support-Only releases unavailable on public Maven Central. Open-source resolution requires upgrading to Spring Boot `4.0.x` / Spring Framework `7.0.9+` (major migration reserved for explicit user approval).
- **Codebase Applicability Audit:** `Select-String` across all files in `backend/src` found **zero** references to `XsltView`, `XsltViewResolver`, `SseEmitter`, or `TEXT_EVENT_STREAM`. TeamFlow serves REST JSON responses only and uses STOMP over WebSocket (`/ws`), making both CVEs **not applicable** to TeamFlow's attack surface.
- **CI Integration:** `.github/workflows/ci.yml` executes `gitleaks/gitleaks-action@v2` and `aquasecurity/trivy-action@0.28.0` alongside `.github/dependabot.yml`.
