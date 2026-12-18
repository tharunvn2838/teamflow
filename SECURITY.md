# TeamFlow — Security Architecture

## 1. Threat Model & Core Principles

TeamFlow is a multi-tenant SaaS application where users collaborate inside isolated workspaces. Security is designed around **defense in depth**, **fail-closed defaults**, and **zero hardcoded secrets**.

---

## 2. Authentication & Session Design (Phase 2 Blueprint)

- **Password Storage**: BCrypt (`BCryptPasswordEncoder`, strength `12`). Passwords are never logged or serialized.
- **Access Tokens (JWT)**:
  - Signed with HMAC-SHA256 (`HS256`) using a 256-bit+ secret injected via `JWT_SECRET`.
  - Short-lived (`15 minutes` default).
  - Stored **strictly in client memory** (never in `localStorage` or `sessionStorage`) to eliminate XSS token exfiltration.
- **Refresh Tokens**:
  - Cryptographically random opaque tokens; stored in PostgreSQL as **SHA-256 hashes** (`refresh_tokens.token_hash`).
  - Delivered via `HttpOnly`, `SameSite=Lax` (configurable `Secure` flag in production HTTPS) cookie scoped to `/api/v1/auth`.
  - **Rotation & Reuse Detection**: Every refresh rotates the token within a `token_family_id`. Reuse of an already-rotated token revokes the entire token family immediately.
- **Account Enumeration Protection**: Forgot-password and email-verification resend endpoints always return uniform `200 OK` responses regardless of whether an email exists.
- **Rate Limiting**: Sliding-window rate limiting on authentication endpoints (`/auth/login`, `/auth/register`, `/auth/forgot-password`, `/auth/resend-verification`).

---

## 3. Authorization & Workspace Isolation (Phase 3+ Blueprint)

- **Spring Security 6 Filter Chain**: Stateless (`SessionCreationPolicy.STATELESS`), explicit public endpoint allowlist (`/api/v1/health`, `/api/v1/auth/**`, `/actuator/health`, OpenAPI docs in dev), all other `/api/**` endpoints denied by default unless authenticated.
- **Role-Based Access Control (RBAC)** per workspace:
  - `OWNER`: Full workspace management, billing/deletion, role management, projects, tasks.
  - `ADMIN`: Project creation/archiving, member invitations/removals (excluding owners), task management.
  - `MEMBER`: Create/edit/assign permitted tasks, comment, update status.
  - `VIEWER`: Read-only access to workspace projects, tasks, and analytics.
- **Tenant Isolation**:
  - Every workspace-scoped API validates membership via `WorkspaceAuthorizationService` (`requireMembership` / `requirePermission`) and method-security support (`@EnableMethodSecurity`).
  - Cross-workspace resource IDs (members, invitations) are queried by `(id, workspaceId)` and return `404` or `403` without leaking existence across tenants.
  - Anti-escalation & invariant rules: members cannot modify their own role; `ADMIN` cannot modify `OWNER`/`ADMIN` or assign `ADMIN`/`OWNER`; sole `OWNER` cannot leave or be demoted/removed; invitation acceptance enforces email match with the authenticated account and stores only SHA-256 token digests.
  - Database composite foreign keys enforce workspace consistency across `projects`, `project_members`, `tasks`, `subtasks`, `labels`, and `task_labels` so cross-workspace associations are impossible even at the SQL layer.
  - Project leads, project members, task assignees, and task labels are validated server-side to belong to the target workspace; leaving or being removed from a workspace automatically unassigns tasks and project roles in that workspace.
  - **Phase 5 Kanban & Dashboard Enforcement**: `PATCH /api/v1/tasks/{taskId}/move` enforces `TASK_WRITE` (`MEMBER`+), preventing `VIEWER` users or non-members from moving cards (`403`), and enforces optimistic `version` checks (`409` on concurrent edits); `GET /api/v1/workspaces/{workspaceId}/dashboard` and global `CommandPalette` task searches are strictly workspace-scoped. Frontend permission-aware controls (`canWrite`) only mirror backend RBAC policies and never substitute for them.
  - **Phase 6 Collaboration, Real-Time & Export Controls**:
    - **Comment Moderation & XSS Prevention**: `VIEWER` is blocked from posting/editing (`COMMENT_WRITE` required); only authors edit their own comments; `ADMIN`/`OWNER` (`COMMENT_MODERATE`) can moderate inappropriate comments; `MentionSanitizer` strips HTML/script blocks and `javascript:`/`data:` URIs on write, while `SafeMarkdown` renders pure React elements without `dangerouslySetInnerHTML`. Mentions are validated on the backend to belong strictly to the active workspace (`INVALID_MENTION` otherwise).
    - **WebSocket STOMP Security**: `StompAuthChannelInterceptor` requires a valid Bearer JWT in STOMP `CONNECT` headers (zero URL tokens), checks `User::isActive`, and restricts `SUBSCRIBE` strictly to `/user/queue/notifications`.
    - **CSV Formula Injection Defense**: `CsvExportService` prefixes leading `=`, `+`, `-`, `@`, `\t`, and `\r` characters with `'` prior to RFC-4180 quoting across all exported reports.

---

## 4. Transport, CORS & Input Security

- **CORS**: Explicit allowlist via `APP_CORS_ALLOWED_ORIGINS` (e.g., `http://localhost:5173` in local dev, production domain behind Nginx HTTPS in prod). `allowCredentials = true` is paired only with explicit origins (never `*`).
- **Input Validation**: Jakarta Bean Validation (`@Valid`) on all request DTOs and Zod schema validation on frontend forms.
- **SQL Injection Prevention**: Parameterized JPA / JPQL / Criteria `Specification` queries only; zero string-concatenated SQL.
- **Secret Management**: All secrets (`DB_PASSWORD`, `JWT_SECRET`, SMTP credentials) are injected via environment variables. `.env` is excluded from Git and Docker build contexts.
