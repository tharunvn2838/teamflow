# TeamFlow — Analytics Metrics & Report Export

## 1. Metric Definitions (`AnalyticsService`)

All workspace analytics are computed server-side from authorized PostgreSQL rows (`findAllForWorkspaceAnalytics`, excluding `ARCHIVED` projects unless `includeArchived=true`).

| Metric | Definition & Edge Cases |
|---|---|
| `totalTasks` | Count of workspace tasks matching active filters (`from`, `to`, `projectId`, `assigneeId`, `status`, `priority`) |
| `completedTasks` | Matching tasks with `status == DONE` |
| `pendingTasks` | `totalTasks - completedTasks` |
| `inProgressTasks` | Matching tasks with `status IN (IN_PROGRESS, IN_REVIEW)` |
| `overdueTasks` | Open tasks (`status != DONE`) with `dueDate != null` and `dueDate < today (UTC)` |
| `unassignedTasks` | Matching tasks where `assignee_id IS NULL` |
| `completionRatePercent` | `(completedTasks / totalTasks) * 100` rounded to 1 decimal place (`0.0` when `totalTasks == 0`) |
| `activeProjects` | Workspace projects with `status IN (ACTIVE, PLANNED)` |
| `overdueProjects` | Projects with `dueDate < today` and `status NOT IN (COMPLETED, ARCHIVED)` |
| `averageCompletionHours` | Mean duration `(completedAt - createdAt)` in hours across tasks with `completedAt != null` (`null` when 0 samples exist) |
| `dailyTrends` | Per-day counts grouped strictly by `createdAt::date` and `completedAt::date` across `[from, to]` — **no historical backfill is fabricated** |
| `workload` | `assignedTasks`, `completedTasks`, `pendingTasks`, `overdueTasks` per member + workspace `unassignedTasks` (measures workload distribution only, not individual employee productivity) |

---

## 2. Calendar Date Semantics

- Due dates (`tasks.due_date`) and milestone target dates (`project_milestones.target_date`) are stored as PostgreSQL `DATE` (`YYYY-MM-DD`) columns without timestamps.
- Frontend calendar views format and group `YYYY-MM-DD` strings directly using local calendar coordinates (`new Date(y, m - 1, d)` / `Intl.DateTimeFormat('en-CA', { timeZone })`) so UTC timezone conversions never shift deadlines across day boundaries.

---

## 3. CSV Report Exports & Injection Defense (`CsvExportService`)

- **Endpoints**: `GET /api/v1/workspaces/{workspaceId}/reports/tasks` (`ALL`, `COMPLETION`, `OVERDUE`, `FILTERED`) and `GET /api/v1/workspaces/{workspaceId}/reports/workload`.
- **Authorization**: Enforces `WorkspacePermission.WORKSPACE_READ` and identical filter scoping (`projectId`, `assigneeId`, `status`, `priority`, `from`, `to`, `includeArchived`).
- **OWASP CSV Formula Neutralization**: `CsvExportService.csvCell` prefixes any leading `=`, `+`, `-`, `@`, `\t`, or `\r` with a single quote `'` before applying RFC-4180 double-quote escaping.
