# TeamFlow — API Conventions & Documentation

## 1. Base URL & Versioning

All REST endpoints are versioned under `/api/v1`:
- Local Backend: `http://localhost:8080/api/v1`
- Reverse Proxy (Nginx): `http://localhost/api/v1`
- OpenAPI 3 Specification: `/v3/api-docs`
- Swagger UI: `/swagger-ui.html`
- Actuator Health: `/actuator/health`

---

## 2. Standard Response Envelopes

### Success Response (`ApiResponse<T>`)

```json
{
  "success": true,
  "message": "System healthy",
  "data": { ... },
  "timestamp": "2026-12-14T16:20:00Z",
  "correlationId": "b9f4e2a1-..."
}
```

### Paginated Response (`PageResponse<T>`)

```json
{
  "items": [ ... ],
  "page": 0,
  "size": 20,
  "totalElements": 142,
  "totalPages": 8,
  "first": true,
  "last": false
}
```

Pagination constraints (enforced server-side):
- Default `page`: `0`
- Default `size`: `20`
- Maximum `size`: `100`

### Error Response (`ErrorResponse`)

```json
{
  "success": false,
  "status": 400,
  "error": "VALIDATION_ERROR",
  "message": "Request validation failed",
  "path": "/api/v1/...",
  "correlationId": "b9f4e2a1-...",
  "timestamp": "2026-12-14T16:20:00Z",
  "fieldErrors": {
    "email": "must be a well-formed email address"
  }
}
```

---

## 3. HTTP Status Code Standards

| Status | Usage |
|---|---|
| `200 OK` | Successful `GET`, `PUT`, `PATCH`, or action returning payload |
| `201 Created` | Resource creation (`POST`) |
| `204 No Content` | Successful deletion or logout without body |
| `400 Bad Request` | Malformed JSON, validation failure, invalid state transition |
| `401 Unauthorized` | Missing, expired, or invalid JWT / refresh cookie |
| `403 Forbidden` | Authenticated user lacks required workspace/project role |
| `404 Not Found` | Resource missing or inaccessible in current workspace (prevents cross-tenant enumeration) |
| `409 Conflict` | Duplicate unique value or optimistic-lock version mismatch (`ObjectOptimisticLockingFailureException`) |
| `429 Too Many Requests` | Rate-limit threshold exceeded |
| `500 Internal Server Error` | Unhandled server exception (details logged server-side with `correlationId`, never leaked to client) |

---

## 4. Correlation & Tracing

Every response includes `X-Correlation-ID`. If the client supplies a valid `X-Correlation-ID` header, the backend preserves it; otherwise it generates a UUID v4 and attaches it to SLF4J MDC and response headers.

---

## 5. Implemented Endpoints (Phase 1)

### `GET /api/v1/health`

Checks application readiness and executes a live database connectivity + Flyway schema verification query against PostgreSQL.

**Response (`200 OK`)**:
```json
{
  "success": true,
  "message": "TeamFlow backend is operational",
  "data": {
    "status": "UP",
    "service": "teamflow-backend",
    "version": "1.0.0",
    "database": {
      "status": "UP",
      "product": "PostgreSQL",
      "version": "16.14",
      "flywaySchemaVersion": "1"
    },
    "timestamp": "2026-12-14T16:20:00Z"
  },
  "timestamp": "2026-12-14T16:20:00Z",
  "correlationId": "..."
}
```

---

## 6. Implemented Endpoints (Phase 2 — Authentication & Users)

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Public (Rate-limited) | Register user, hash password with BCrypt (cost 12), issue verification token |
| `POST` | `/api/v1/auth/login` | Public (Rate-limited) | Authenticate credentials, return short-lived JWT + set `HttpOnly` refresh cookie |
| `POST` | `/api/v1/auth/refresh` | Refresh Cookie | Rotate `HttpOnly` refresh token (with family reuse detection) and issue new JWT |
| `POST` | `/api/v1/auth/logout` | Refresh Cookie | Revoke current refresh token and clear `HttpOnly` cookie |
| `POST` | `/api/v1/auth/verify-email` | Public (Rate-limited) | Validate single-use email verification token and mark user verified |
| `POST` | `/api/v1/auth/resend-verification` | Public (Rate-limited) | Enumeration-safe verification email resend |
| `POST` | `/api/v1/auth/forgot-password` | Public (Rate-limited) | Enumeration-safe password reset request |
| `POST` | `/api/v1/auth/reset-password` | Public (Rate-limited) | Reset password using single-use token and revoke all active refresh sessions |
| `GET` | `/api/v1/auth/sessions` | Bearer JWT | List active non-revoked refresh sessions for the current user |
| `DELETE` | `/api/v1/auth/sessions/{sessionId}` | Bearer JWT | Revoke an active refresh session owned by the current user |
| `GET` | `/api/v1/users/me` | Bearer JWT | Fetch current authenticated user profile |
| `PATCH` | `/api/v1/users/me` | Bearer JWT | Update `fullName` and optional `avatarUrl` |
| `POST` | `/api/v1/users/me/change-password` | Bearer JWT | Verify current password, update BCrypt hash, revoke all active sessions |

### Example: `POST /api/v1/auth/login`

Request:
```json
{
  "email": "alice@teamflow.dev",
  "password": "StrongPassword1"
}
```

Response (`200 OK` + `Set-Cookie: tf_refresh_token=...; HttpOnly; SameSite=Lax; Path=/api/v1/auth`):
```json
{
  "success": true,
  "message": "Login successful",
  "data": {
    "accessToken": "<short-lived-jwt>",
    "tokenType": "Bearer",
    "expiresInSeconds": 900,
    "user": {
      "id": "b17a6c2a-...",
      "email": "alice@teamflow.dev",
      "fullName": "Alice Mercer",
      "avatarUrl": null,
      "emailVerified": false,
      "active": true,
      "createdAt": "2026-12-14T16:30:00Z",
      "updatedAt": "2026-12-14T16:30:00Z"
    }
  },
  "timestamp": "2026-12-14T16:30:00Z",
  "correlationId": "..."
}
```

---

## 7. Implemented Endpoints (Phase 3 — Workspaces, Members & Invitations)

All Phase 3 endpoints require `Authorization: Bearer <accessToken>` and enforce server-side RBAC + multi-tenant isolation.

| Method | Endpoint | Min Role / Rule | Description |
|---|---|---|---|
| `POST` | `/api/v1/workspaces` | Authenticated | Create workspace; creator becomes `OWNER` |
| `GET` | `/api/v1/workspaces` | Authenticated | List workspaces where current user is a member |
| `GET` | `/api/v1/workspaces/{workspaceId}` | `VIEWER` | Get workspace details |
| `PATCH` | `/api/v1/workspaces/{workspaceId}` | `ADMIN` | Update name, description, default member role, invite policy |
| `DELETE` | `/api/v1/workspaces/{workspaceId}` | `OWNER` | Permanently delete workspace |
| `POST` | `/api/v1/workspaces/{workspaceId}/leave` | Member | Leave workspace (blocked with `409` if sole `OWNER`) |
| `GET` | `/api/v1/workspaces/{workspaceId}/members` | `VIEWER` | List workspace members |
| `PATCH` | `/api/v1/workspaces/{workspaceId}/members/{memberId}/role` | `ADMIN` / `OWNER` | Change member role (blocks self-change & escalation) |
| `DELETE` | `/api/v1/workspaces/{workspaceId}/members/{memberId}` | `ADMIN` / `OWNER` | Remove member (protects final `OWNER`) |
| `POST` | `/api/v1/workspaces/{workspaceId}/transfer-ownership` | `OWNER` | Atomically transfer ownership to another member |
| `GET` | `/api/v1/workspaces/{workspaceId}/audit-logs` | `ADMIN` | View recent workspace audit trail events |
| `POST` | `/api/v1/workspaces/{workspaceId}/invitations` | `ADMIN` (or `MEMBER` if enabled) | Invite email with SHA-256 hashed single-use token |
| `GET` | `/api/v1/workspaces/{workspaceId}/invitations` | `ADMIN` (or `MEMBER` if enabled) | List pending workspace invitations |
| `POST` | `/api/v1/workspaces/{workspaceId}/invitations/{invitationId}/resend` | `ADMIN` (or `MEMBER` if enabled) | Regenerate token & extend expiration |
| `DELETE` | `/api/v1/workspaces/{workspaceId}/invitations/{invitationId}` | `ADMIN` (or `MEMBER` if enabled) | Revoke pending invitation |
| `GET` | `/api/v1/invitations/me` | Authenticated | List pending invitations addressed to current user's email |
| `GET` | `/api/v1/invitations/{token}` | Authenticated | Preview invitation by raw token |
| `POST` | `/api/v1/invitations/{token}/accept` | Matching Email | Accept invitation by token |
| `POST` | `/api/v1/invitations/{token}/decline` | Matching Email | Decline invitation by token |
| `POST` | `/api/v1/invitations/id/{invitationId}/accept` | Matching Email | Accept pending invitation by ID |
| `POST` | `/api/v1/invitations/id/{invitationId}/decline` | Matching Email | Decline pending invitation by ID |

---

## 8. Implemented Endpoints (Phase 4 — Projects, Tasks, Labels & Subtasks)

### Projects & Project Members
| Method | Endpoint | Min Role | Description |
|---|---|---|---|
| `POST` | `/api/v1/workspaces/{workspaceId}/projects` | `ADMIN` | Create project with unique uppercase key (`ENG`) |
| `GET` | `/api/v1/workspaces/{workspaceId}/projects` | `VIEWER` | List projects (`?includeArchived=false\|true`) with task progress counts |
| `GET` | `/api/v1/workspaces/{workspaceId}/projects/{projectId}` | `VIEWER` | Get project details |
| `PATCH` | `/api/v1/workspaces/{workspaceId}/projects/{projectId}` | `ADMIN` | Edit project name, description, status, priority, lead, dates |
| `POST` | `/api/v1/workspaces/{workspaceId}/projects/{projectId}/archive` | `ADMIN` | Archive project |
| `POST` | `/api/v1/workspaces/{workspaceId}/projects/{projectId}/restore` | `ADMIN` | Restore archived project to `ACTIVE` |
| `DELETE` | `/api/v1/workspaces/{workspaceId}/projects/{projectId}` | `ADMIN` | Delete project permanently |
| `GET` | `/api/v1/workspaces/{workspaceId}/projects/{projectId}/members` | `VIEWER` | List assigned project members |
| `POST` | `/api/v1/workspaces/{workspaceId}/projects/{projectId}/members` | `ADMIN` | Assign a workspace member to the project |
| `DELETE` | `/api/v1/workspaces/{workspaceId}/projects/{projectId}/members/{userId}` | `ADMIN` | Remove project member |

### Tasks, Search/Filtering/Pagination, Labels & Subtasks
| Method | Endpoint | Min Role | Description |
|---|---|---|---|
| `POST` | `/api/v1/projects/{projectId}/tasks` | `MEMBER` | Create task (allocates sequential `KEY-N` under pessimistic lock) |
| `GET` | `/api/v1/projects/{projectId}/tasks` | `VIEWER` | Server-side search (`search`), filter (`status`, `priority`, `assigneeId`, `unassignedOnly`, `dueFrom`, `dueTo`, `labelIds`), sort (`createdAt`, `updatedAt`, `dueDate`, `priority`, `title`), and paginate (`page`, `size` default 20 / max 100) |
| `GET` | `/api/v1/workspaces/{workspaceId}/tasks` | `VIEWER` | Workspace-wide server-side task search, filter, sort, and pagination |
| `GET` | `/api/v1/tasks/assigned-to-me` | Authenticated | Paginated tasks assigned to the current user across authorized workspaces |
| `GET` | `/api/v1/tasks/{taskId}` | `VIEWER` | Get full task details |
| `PATCH` | `/api/v1/tasks/{taskId}` | `MEMBER` | Full task update (supports optimistic-lock `version`) |
| `PATCH` | `/api/v1/tasks/{taskId}/status` | `MEMBER` | Transition status (`TODO`, `IN_PROGRESS`, `IN_REVIEW`, `DONE`) |
| `PATCH` | `/api/v1/tasks/{taskId}/assignee` | `MEMBER` | Assign/reassign/unassign task (validates workspace membership) |
| `DELETE` | `/api/v1/tasks/{taskId}` | `MEMBER` | Delete task |
| `POST` / `DELETE` | `/api/v1/tasks/{taskId}/labels/{labelId}` | `MEMBER` | Attach or detach workspace label |
| `GET` / `POST` / `PATCH` / `DELETE` | `/api/v1/workspaces/{workspaceId}/labels[/{labelId}]` | `VIEWER` / `MEMBER` | Manage workspace-scoped labels |
| `GET` / `POST` / `PATCH` / `DELETE` | `/api/v1/tasks/{taskId}/subtasks[/{subtaskId}]` | `VIEWER` / `MEMBER` | Manage ordered task subtasks (`PUT .../reorder` supported) |

---

## 9. Implemented Endpoints (Phase 5 — Kanban Ordering & Operational Dashboard)

| Method | Endpoint | Min Role | Description |
|---|---|---|---|
| `PATCH` | `/api/v1/tasks/{taskId}/move` | `MEMBER` | Atomically move a task across/within Kanban columns (`targetStatus`, `targetIndex`, optional optimistic-lock `version`); updates midpoint `position` and resequences column gaps under project lock; returns `409 Conflict` on stale version and `403` for `VIEWER` |
| `GET` | `/api/v1/workspaces/{workspaceId}/dashboard` | `VIEWER` | Compute workspace-scoped operational dashboard summary (`activeProjects`, `totalTasks`, `assignedToMe`, `completedTasks`, `overdueTasks`, `projects`, `upcomingDeadlines`, `recentlyUpdatedTasks`) from PostgreSQL aggregations |

### Example: `PATCH /api/v1/tasks/{taskId}/move`

Request:
```json
{
  "targetStatus": "IN_PROGRESS",
  "targetIndex": 0,
  "version": 1
}
```

Response (`200 OK`):
```json
{
  "success": true,
  "message": "Task moved",
  "data": {
    "id": "49c5ebe5-...",
    "taskKey": "P5QA-1",
    "status": "IN_PROGRESS",
    "position": 1500.0,
    "version": 2
  }
}
```

---

## 10. Implemented Endpoints (Phase 6 — Collaboration, Notifications, Calendar, Milestones & Analytics)

### Comments, Mentions & Watchers
| Method | Endpoint | Min Role | Description |
|---|---|---|---|
| `GET` | `/api/v1/tasks/{taskId}/comments` | `VIEWER` | Paginated top-level comments (`page`, `size`) with nested 1-level replies and resolved `@mentions` |
| `POST` | `/api/v1/tasks/{taskId}/comments` | `MEMBER` | Post top-level comment or 1-level reply (`parentCommentId`); validates workspace mentions and sanitizes XSS |
| `PATCH` | `/api/v1/comments/{commentId}` | Author (`MEMBER`+) | Edit own comment, marks `edited=true`, updates mention links |
| `DELETE` | `/api/v1/comments/{commentId}` | Author or `ADMIN`+ | Delete own comment or moderate comment |
| `GET` | `/api/v1/tasks/{taskId}/watchers` | `VIEWER` | List active workspace members following the task |
| `POST` / `DELETE` | `/api/v1/tasks/{taskId}/watch` | `VIEWER`+ | Follow or unfollow task updates |

### Notifications, Preferences & Activity
| Method | Endpoint | Auth / Min Role | Description |
|---|---|---|---|
| `GET` | `/api/v1/notifications` | Authenticated | Paginated notifications (`unreadOnly`, `type`, `page`, `size`) |
| `GET` | `/api/v1/notifications/unread-count` | Authenticated | Real-time badge unread count (`unreadCount`) |
| `PATCH` | `/api/v1/notifications/{notificationId}/read` | Recipient | Mark notification read |
| `POST` | `/api/v1/notifications/read-all` | Authenticated | Mark all unread notifications read |
| `DELETE` | `/api/v1/notifications/{notificationId}` | Recipient | Dismiss/delete notification |
| `GET` / `PATCH` | `/api/v1/users/me/notification-preferences` | Authenticated | Get or update category toggles, channel switches, and `reminderHoursBefore` |
| `GET` | `/api/v1/tasks/{taskId}/activity` | `VIEWER` | Chronological task activity timeline |
| `GET` | `/api/v1/projects/{projectId}/activity` | `VIEWER` | Project-level activity feed |
| `GET` | `/api/v1/workspaces/{workspaceId}/activity` | `VIEWER` | Workspace-wide activity feed with `actionType` filter |
| `WS (STOMP)` | `/ws` → `/user/queue/notifications` | JWT Header | Authenticated real-time push notifications (`Authorization: Bearer <jwt>` in STOMP `CONNECT` header) |

### Milestones, Calendar, Analytics & CSV Exports
| Method | Endpoint | Min Role | Description |
|---|---|---|---|
| `GET` | `/api/v1/projects/{projectId}/milestones` | `VIEWER` | Ordered project milestones |
| `POST` | `/api/v1/projects/{projectId}/milestones` | `ADMIN` | Create project milestone |
| `PATCH` / `DELETE` | `/api/v1/milestones/{milestoneId}` | `ADMIN` | Edit, complete, or remove milestone |
| `GET` | `/api/v1/workspaces/{workspaceId}/calendar` | `VIEWER` | Tasks (`dueDate`) and project milestones in `[from, to]` |
| `PATCH` | `/api/v1/tasks/{taskId}/due-date` | `MEMBER` | Reschedule task due date cleanly from calendar |
| `GET` | `/api/v1/workspaces/{workspaceId}/analytics/overview` | `VIEWER` | Unified task, project, workload, trend, and metric-definition overview |
| `GET` | `/api/v1/workspaces/{workspaceId}/analytics/{tasks\|projects\|workload\|trends}` | `VIEWER` | Focused server-side analytics slices |
| `GET` | `/api/v1/workspaces/{workspaceId}/reports/tasks` | `VIEWER` | Download filtered/completion/overdue task report as OWASP formula-safe `text/csv` |
| `GET` | `/api/v1/workspaces/{workspaceId}/reports/workload` | `VIEWER` | Download member workload distribution as `text/csv` |
