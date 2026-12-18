# TeamFlow — Testing Strategy, Coverage & Execution Guide

---

## 1. Test Pyramid & Executed Suites (Final Release Verification)

| Layer | Framework & Scope | Latest Executed Result |
|---|---|---|
| **Backend Unit, WebMvc & Postgres IT** | JUnit 5, Mockito, MockMvc + Testcontainers PostgreSQL 16 (`mvn -B clean verify jacoco:report`) | **`90 / 90` passed** (`86` unit/WebMvc + `4` `*PostgresIT` suites: `HealthPostgresIT`, `AuthPostgresIT`, `WorkspacePostgresIT`, `ProjectAndTaskPostgresIT`; `0` failures, `0` errors, `0` skipped) |
| **Backend Coverage (JaCoCo)** | JaCoCo `0.8.12` across `126` classes | **`87.82%` line coverage** (`3,136 / 3,571` lines); **`com.teamflow.auth: 95.73%`** (`426 / 445`; **`JwtService` `100%`**, **`AuthService` `98.06%`**, `RefreshTokenService` `87.84%`), **`WorkspaceAuthorizationService: 100%`** (`19 / 19`), `config: 100%`, `common.metrics: 100%`, `common.health: 97.37%`, `common.exception: 94.12%`, `activity: 90.41%`, `comment: 88%`, `task: 87.62%`, `project: 86.12%`, `workspace: 85.57%`, `notification: 84.94%`, `analytics: 78.73%` |
| **Frontend Component & Unit** | Vitest, React Testing Library, `@vitest/coverage-v8` (`npm run test:coverage`) | **14 / 14 suites, 54 / 54 passed** (**`80.1%` line coverage**, `78.31%` statements, `73.09%` branches; `src/features/auth: 91.48%`, `src/lib/api: 99.19%`, `src/lib/validation: 100%`, `src/hooks: 92.95%`, `src/stores: 100%`, `src/features/projects: 82.25%`, `src/features/workspaces: 81.6%`, `src/features/analytics: 86.51%`, `src/features/comments: 80.72%`) |
| **Lint & Type Check** | ESLint `9.17.0`, TypeScript `5.7.2` (`tsc -b`), Vite `6.4.6` | **0 errors, 0 warnings**, `2,868` modules built cleanly in `9.96s` (`index-*.js` `269.32 kB` / `79.00 kB` gzip) |
| **End-to-End Multi-User** | Playwright (`@playwright/test`) headless Chrome against live Dockerized Nginx + Unprivileged Frontend + Spring Boot + PostgreSQL 16 (`PLAYWRIGHT_BASE_URL=http://localhost`) | **1 / 1 full 14-workflow multi-user scenario passed** (`17.3s` spec / `18.7s` runner) |

---

## 2. Backend Suites (`backend/src/test`)

```bash
cd backend
mvn -B test jacoco:report       # Unit + @WebMvcTest suites + JaCoCo HTML/CSV report
mvn -B verify                   # Includes *PostgresIT.java via Testcontainers (requires Docker daemon)
```

- **Phase 1:** `HealthControllerTest`, `HealthServiceTest`, `HealthPostgresIT`
- **Phase 2:** `JwtServiceTest`, `RefreshTokenServiceTest`, `AuthServiceTest`, `RateLimitServiceTest`, `AuthControllerTest`, `UserServiceTest`, `AuthPostgresIT`
- **Phase 3:** `WorkspaceServiceTest`, `WorkspaceInvitationServiceTest`, `WorkspaceControllerTest`, `WorkspacePostgresIT`
- **Phase 4:** `ProjectServiceTest`, `TaskServiceTest`, `SubtaskAndLabelServiceTest`, `ProjectAndTaskControllerTest`, `ProjectAndTaskPostgresIT`
- **Phase 5:** `TaskMoveAndDashboardTest` (Kanban midpoint ordering, stale `@Version` `409`, `VIEWER` `403`, `DashboardService`)
- **Phase 6:** `TaskCommentServiceTest`, `NotificationAndSchedulerTest`, `AnalyticsAndCsvExportTest`, `Phase6ControllersWebMvcTest`
- **Phase 7:** `SecurityHeadersAndMetricsTest` (CSP/FrameOptions/Referrer/Nosniff headers + `TeamFlowMetrics`), `ActivityAndDemoSeederTest` (`ActivityEventService` feeds & truncation + `DemoDataSeeder` idempotency), `GlobalExceptionHandlerTest` (`409` optimistic lock/integrity, `403`, `404 NoResourceFoundException`, `500` redaction), `AuthAndSecurityCoverageTest` (refresh reuse/revocation, email verify, password reset, rate limit, security filter/handlers), `TaskCommentServiceCoverageTest` (threaded replies, `@mentions`, sanitization, moderation), `TaskServiceCoverageTest` (search/filters, Kanban ordering, optimistic lock, subtasks/labels), and `WorkspaceAndProjectWebMvcFullTest` (workspace/member/invitation/project RBAC & validation)

---

## 3. Frontend Suites (`frontend/src/test` & `frontend/e2e`)

```bash
cd frontend
npm run lint
npm run format:check
npm run test:coverage
npm run build
npm run test:e2e                # Requires running backend :8080 + vite preview :5173
```

### Vitest Suites (`14` files, `54` tests)
- `App.test.tsx`: Unauthenticated redirect, authenticated `AppShell`, live health banner
- `AuthForms.test.tsx`: Login, Register, Forgot Password, Reset Password validation
- `WorkspaceFlow.test.tsx`: `WorkspaceSwitcher` and `VIEWER` permission-aware UI
- `ProjectTaskFlow.test.tsx`: `ProjectsPage`, `TaskFormDialog`, `ProjectDetailPage` search/filters
- `Phase5KanbanDashboard.test.tsx`: `DashboardPage`, `KanbanBoardView` optimistic move + rollback, `CommandPalette` (`Ctrl+K`), view mode persistence, `useTheme`
- `Phase6CollaborationAnalytics.test.tsx`: `CommentThreadPanel`, `SafeMarkdown`, `@mention` autocomplete, `NotificationsPage`, `CalendarPage`, `AnalyticsPage`, CSV downloads, `ActivityTimeline`
- `Phase7CoverageBoost.test.tsx`: `SafeMarkdown` XSS safety, `SettingsPage` theme/notification prefs/active sessions, `MyTasksPage`, `WorkspacesPage` & `NotificationBell`
- `Phase7ApiAndAuthRecovery.test.tsx`: Axios refresh-token interceptor recovery, `client.ts` contracts, `ForgotPasswordPage`/`ResetPasswordPage`/`VerifyEmailPage`, `ProtectedRoute`/`PublicOnlyRoute`
- `Phase7PagesAndStoresCoverage.test.tsx`: `ErrorBoundary` fallback/recovery, store state transitions, shared dialogs & badges
- `Phase7AppShellProjectsQuickCreate.test.tsx`: `AppShell` navigation/sidebar/theme toggle, `ProjectsPage` create/archive/filters, `QuickCreateTaskDialog`, `ProjectFormDialog`
- `Phase7DetailDrawerAndRealtime.test.tsx`: `TaskDetailDrawer` field/label/subtask/delete mutations, `ProjectDetailPage` Board/List/Overview/Members/Labels, `WorkspacesPage` switcher & invitations, `NotificationBell` read navigation, STOMP realtime hook
- `Phase7KanbanActivityAnalyticsList.test.tsx`: Project List inline updates/sorting/filtering, `CommentThreadPanel` reply/edit/delete, `CalendarPage` Week/Agenda/Today views, `AnalyticsPage` filters & `KanbanBoardPage`
- `Phase7DashboardSystemDirect.test.tsx`: `DashboardPage` widgets/actions, `SystemFoundationPage`, `TaskDirectPage`, `ActivityPage`
- `Phase7FrontendHardening.test.tsx`: Error extraction, `WorkspaceSettingsPage` updates/audit/leave/delete, `AcceptInvitationPage`, `TeamMembersPage` RBAC/invitations/ownership transfer

### Playwright Multi-User E2E (`frontend/e2e/teamflow.spec.ts`)
Covers all 14 end-to-end SaaS workflows across **4 distinct isolated user accounts (`Owner`, `Member`, `Viewer`, `Outsider`)**:
1. Unauthenticated redirect from `/dashboard` -> `/login`
2. Owner registration + login UI flow
3. Workspace creation via UI
4. Inviting Member & Viewer + UI/API invitation acceptance across browser contexts
5. Project creation (`Alpha Launch`, `ALPH`)
6. Task creation & assignment to Member
7. Kanban task move (`IN_PROGRESS`) & PostgreSQL persistence verified across browser reload
8. Comment creation with `@[E2E Member](uuid)` mention + `<script>` XSS neutralization
9. Member receives persisted assignment/mention notification in `/notifications`
10. Calendar view displays scheduled task
11. Analytics page renders KPIs & triggers real `.csv` report download
12. `VIEWER` role enforcement (API `403` on task move + UI hides `New Project`)
13. Cross-workspace tenant isolation (`Outsider` receives `403` on workspace & task APIs)
14. Sign Out clears session and restores `/login` protection on `/dashboard`
