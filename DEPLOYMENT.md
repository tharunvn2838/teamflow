# TeamFlow — Deployment, Operations & Disaster Recovery Guide

This guide covers environment separation, production Docker deployment, TLS ingress, observability scraping, PostgreSQL backup/restore procedures, rollback steps, and hosting options.

---

## 1. Environment Matrix

| Environment | Spring Profile | Swagger / OpenAPI | Dev Email Link Logs | Auth Cookie `Secure` | Database |
|---|---|---|---|---|---|
| **Local Dev** | `dev` (or `dev,demo`) | Enabled | Enabled | `false` (`http://localhost`) | Local PostgreSQL 16 or Compose |
| **Automated Test** | `test` | Disabled | Disabled | `false` | Testcontainers PostgreSQL 16 / `@WebMvcTest` |
| **Staging** | `prod` | Disabled | Disabled | `true` (HTTPS) | Managed PostgreSQL 16 |
| **Production** | `prod` | Disabled | Disabled | `true` (HTTPS) | Managed PostgreSQL 16 (private network) |

> **Fail-Fast Validation:** Startup immediately aborts in `JwtService` if `JWT_SECRET` is blank or shorter than 32 bytes (256 bits). Never deploy using example or demo secrets.

---

## 2. Environment Variables Reference

Copy `.env.example` to `.env` (never commit `.env`):

| Variable | Required in Prod | Description |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Yes (`prod`) | Spring profile (`prod`, `dev`, `demo`) |
| `POSTGRES_DB` / `DB_NAME` | Yes | PostgreSQL database name (`teamflow`) |
| `POSTGRES_USER` / `DB_USER` | Yes | Least-privilege application database user |
| `POSTGRES_PASSWORD` / `DB_PASSWORD` | Yes | Strong generated DB password |
| `JWT_SECRET` | Yes | `openssl rand -hex 32` (>= 64 hex chars / >= 32 bytes) |
| `APP_CORS_ALLOWED_ORIGINS` | Yes | Comma-separated exact HTTPS origins (`https://app.teamflow.example.com`) |
| `APP_FRONTEND_BASE_URL` | Yes | Canonical frontend origin for verification/reset links |
| `APP_AUTH_COOKIE_SECURE` | Yes (`true`) | Sets `Secure` attribute on refresh-token `HttpOnly` cookie |
| `APP_AUTH_COOKIE_SAME_SITE` | Optional (`Lax`) | SameSite policy (`Lax` or `Strict`) |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `APP_MAIL_FROM` | Recommended | SMTP credentials for verification, reset, invite & digest mail |
| `DB_POOL_MAX_SIZE` / `DB_POOL_MIN_IDLE` | Optional | HikariCP pool bounds (defaults: `25` / `5`) |
| `MANAGEMENT_HEALTH_MAIL_ENABLED` | Optional | Mail health indicator toggle (`false` default so external SMTP outages do not fail readiness probes) |
| `JAVA_TOOL_OPTIONS` | Optional | Container JVM sizing (e.g. `-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC`) |

---

## 3. Production Docker & TLS Deployment

### Step 1 — Prepare Secrets & TLS Certificates
1. Generate strong secrets:
   ```bash
   openssl rand -hex 32   # JWT_SECRET
   openssl rand -base64 24 # POSTGRES_PASSWORD
   ```
2. Mount valid TLS certificates (`fullchain.pem`, `privkey.pem`, e.g., Let's Encrypt / ACME) into `./nginx/certs/`.

### Step 2 — Launch Production Stack
`docker-compose.prod.yml` isolates PostgreSQL on a private `internal: true` Docker bridge (`teamflow-internal`), enforces non-root containers (`teamflow` UID on backend, UID `101` unprivileged Nginx on frontend), enables HTTPS/HTTP2 + HSTS + CSP in `nginx/nginx.prod.conf`, and blocks `/swagger-ui`, `/v3/api-docs`, and `/actuator/prometheus` at the public edge:

```bash
docker compose -f docker-compose.prod.yml --env-file .env up -d --build
```

### Step 3 — Verify Probes
```bash
curl -fsS https://your-domain.example.com/api/v1/health
curl -fsS https://your-domain.example.com/actuator/health/readiness
```

**Container Verification Summary (2026-12-17 on Docker Engine `29.8.0` / Compose `v5.5.1`):**
- Built multi-stage non-root Alpine images (`teamflow-verify-backend:latest` and `teamflow-verify-frontend:latest`) with per-context `.dockerignore` files and `apk upgrade --no-cache` (`0` OS HIGH/CRITICAL CVEs in Trivy image scans).
- Validated `docker-compose.yml`, `docker-compose.prod.yml`, and `nginx/nginx.prod.conf` (`nginx -t` syntax ok on `nginx:1.27-alpine`).
- Verified isolated 4-container startup (`postgres`, `backend`, `frontend`, `nginx`), clean Flyway `V1`–`V6` execution (`24` public tables), STOMP WebSocket push over `/ws`, Playwright 14-workflow E2E via Nginx, and full database/session persistence across `docker compose restart`.

---

## 4. Observability & Monitoring

- **Health & Kubernetes Probes:** `/actuator/health/liveness` and `/actuator/health/readiness` are enabled (`management.endpoint.health.probes.enabled=true`).
- **Prometheus Metrics:** `/actuator/prometheus` exposes JVM, HTTP latency histograms, HikariCP pool gauges (`hikaricp_connections_*`), and TeamFlow custom counters (`teamflow.notifications.persisted`, `teamflow.notifications.realtime.dispatched`, `teamflow.reminders.sent`, `teamflow.auth.rate_limited`) behind authentication (`SecurityConfig`) and blocked at the public edge (`nginx.prod.conf`). Scrape only from the private Docker/VPC network or authenticated monitoring agent.
- **Structured Logging:** Pattern `%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level [%X{correlationId:-none}] %logger{36} - %msg%n` traces every request end-to-end via `X-Correlation-ID` without logging passwords, JWTs, or refresh cookies.

---

## 5. PostgreSQL Backup & Disaster Recovery

### Backup Command (Custom Compressed Format)
```bash
pg_dump -h <DB_HOST> -p <DB_PORT> -U <DB_USER> -Fc \
  -f "/backups/teamflow_$(date -u +%Y%m%d_%H%M%SZ).dump" teamflow
```

### Restore Verification Procedure (Isolated DB)
Never overwrite a live database directly without verifying on a staging/temporary database first:
```bash
createdb -h <DB_HOST> -p <DB_PORT> -U <DB_USER> teamflow_restore_test
pg_restore -h <DB_HOST> -p <DB_PORT> -U <DB_USER> -d teamflow_restore_test --no-owner teamflow_backup.dump
psql -h <DB_HOST> -p <DB_PORT> -U <DB_USER> -d teamflow_restore_test \
  -c "SELECT count(*) FROM information_schema.tables WHERE table_schema='public';" \
  -c "SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;"
dropdb -h <DB_HOST> -p <DB_PORT> -U <DB_USER> teamflow_restore_test
```

**Verified Drill Result (2026-12-16 on PostgreSQL 16.14):**
- Dump file created: `71,349 bytes` (`-Fc`).
- Restored into isolated `teamflow_restore_test`: **`24` public tables** and **Flyway versions `1` through `6` (`success = t`)** verified cleanly before dropping the temporary database.

### Retention & Flyway Rollback Policy
- Retain daily automated backups for **14–30 days** encrypted at rest (S3/GCS bucket with object versioning) plus pre-deploy snapshots before schema migrations.
- **Flyway Migration Failure:** Do not modify previously applied SQL files. Restore the pre-deploy `pg_dump` snapshot or deploy a forward-fix SQL migration, and redeploy the previous immutable container tag (`ghcr.io/<owner>/teamflow-backend:<prev-tag>`).

---

## 6. Production Hosting Evaluation

| Platform | Backend + Static Fit | Managed Postgres | WebSocket / TLS | Est. Starting Cost (USD/mo) | Trade-offs |
|---|---|---|---|---|---|
| **Docker VPS (Hetzner / DigitalOcean)** | Full Compose stack (`nginx.prod.conf`) | Containerized or Managed DB add-on | Native HTTP/2 + WS + Let's Encrypt | ~\$6–\$18 / mo | Lowest cost; requires OS patching & backup cron maintenance |
| **Railway** | Native Dockerfile deploy (backend + frontend) | Built-in PostgreSQL | Built-in HTTPS + WebSocket | ~\$5–\$20 / mo | Fast setup; usage-based RAM billing (JVM 512MB–1GB) |
| **Render** | Docker Web Service + Static Site | Managed Postgres (free tier expires; paid ~\$7+) | Built-in TLS + WebSocket | ~\$14–\$26 / mo | Zero-config static CDN; starter web services spin down unless paid |
| **Fly.io** | Micro-VMs from `Dockerfile` | Fly Postgres / Supabase | Native Anycast TLS + WS | ~\$10–\$25 / mo | Multi-region edge; requires volume management for Postgres |
| **Google Cloud Run + Cloud SQL** | Containerized backend + GCS/CDN frontend | Cloud SQL PostgreSQL (HA option) | Managed TLS + WS (session affinity) | ~\$35–\$70+ / mo | Enterprise IAM/observability; higher idle minimum cost for Cloud SQL |
| **AWS ECS Fargate + RDS** | Fargate + ALB + S3/CloudFront | Amazon RDS PostgreSQL | ALB TLS + WebSocket sticky targets | ~\$45–\$90+ / mo | Industry enterprise standard; highest setup/VPC complexity |

**Recommendation:** For portfolio/startup launch, **Railway** or a hardened **\$12/mo Docker VPS** running `docker-compose.prod.yml` balances full WebSocket support, Java 21 memory headroom (1–2 GB RAM), and predictable monthly cost; for enterprise scale, **AWS ECS Fargate + RDS** or **Google Cloud Run + Cloud SQL** provides managed backups and IAM integration.
