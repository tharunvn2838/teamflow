# TeamFlow — Frontend Architecture

## 1. Module & Directory Structure

```text
frontend/src/
├── components/
│   ├── common/          # ErrorBoundary
│   ├── layout/          # AppShell (responsive sidebar, topbar, profile dropdown, global modals)
│   ├── shared/          # PageHeader, EmptyState, UserAvatar, ConfirmDialog
│   └── ui/              # Radix/Tailwind UI primitives + Skeleton
├── features/
│   ├── auth/            # authStore (in-memory JWT), ProtectedRoute, PublicOnlyRoute, Auth pages
│   ├── dashboard/       # DashboardPage (KPI cards, deadlines, project progress, health footer)
│   ├── health/          # SystemFoundationPage, PhasePreviewPage (reserved Phase 6 routes)
│   ├── kanban/          # KanbanBoardPage, KanbanBoardView (@dnd-kit), KanbanTaskCard
│   ├── projects/        # ProjectsPage, ProjectDetailPage (Board / List / Overview), ProjectFormDialog
│   ├── search/          # CommandPalette (Ctrl+K / Cmd+K global search & quick actions)
│   ├── settings/        # SettingsPage (Theme Light/Dark/System, Profile, Password, Sessions)
│   ├── tasks/           # MyTasksPage, TaskDetailDrawer, TaskDetailDialog, TaskDirectPage, QuickCreateTaskDialog, TaskFormDialog, TaskBadges
│   └── workspaces/      # workspaceStore, WorkspaceSwitcher, WorkspacesPage, TeamMembersPage, WorkspaceSettingsPage, AcceptInvitationPage
├── hooks/               # useTheme (light | dark | system)
├── lib/
│   ├── api/             # Axios client with silent refresh interceptor + feature API modules
│   ├── utils.ts         # cn helper
│   └── validation/      # Zod form schemas
├── stores/              # uiStore (persisted sidebarCollapsed, projectViewMode, global modal flags)
├── styles/              # globals.css (tokens, light/dark themes, reduced-motion, focus-visible)
├── test/                # Vitest + React Testing Library test suites
└── types/               # Strict TypeScript API response and domain contracts
```

---

## 2. State Management Boundaries

| State Category | Mechanism | Rationale |
|---|---|---|
| **Server State** | **TanStack Query v5** (`staleTime: 30_000`) | Handles caching, background synchronization, targeted invalidation (`['tasks']`, `['projects']`, `['dashboard']`), and optimistic Kanban rollbacks |
| **Auth Identity** | **Zustand (`useAuthStore`) — In-Memory Only** | Short-lived JWT stored strictly in RAM; silent cookie refresh (`POST /api/v1/auth/refresh`) restores session on page reload |
| **Workspace Context** | **Zustand (`useWorkspaceStore`) — Persisted** | Remembers active `workspaceId` in `localStorage` and validates against `listWorkspacesApi()` |
| **Client UI Preferences** | **Zustand (`useUiStore`) — Persisted** | Stores `sidebarCollapsed` and `projectViewMode` (`board` \| `list` \| `overview`) plus transient `commandPaletteOpen` / `quickCreateTaskOpen` flags |
| **Form State** | **React Hook Form + Zod** | Schema-validated forms without polluting global state |

---

## 3. Code Splitting & Routing (`src/App.tsx`)

All authenticated and preview route pages use `React.lazy(...)` wrapped in `<Suspense fallback={<RouteFallback />}>` inside `App.tsx`:
- `/` → `DashboardPage`
- `/my-tasks` → `MyTasksPage`
- `/board` → `KanbanBoardPage`
- `/projects` → `ProjectsPage`
- `/projects/:projectId` → `ProjectDetailPage` (synced with `?task=<uuid>` URL search param for slide-over drawer)
- `/tasks/:taskId` → `TaskDirectPage` (direct navigable task detail view)
- `/workspaces`, `/workspaces/settings`, `/members`, `/settings`
- `/calendar` → `CalendarPage` (Month / Week / Agenda views, due-date rescheduling & milestones)
- `/analytics` → `AnalyticsPage` (lazy-loaded Recharts visualizations & formula-safe CSV downloads)
- `/activity` → `ActivityPage` (workspace chronological event feed)
- `/notifications` → `NotificationsPage` (filterable inbox + real-time STOMP sync)

---

## 4. Kanban Board Architecture & Persistence

1. **Sorting & Fetching**: `KanbanBoardView` queries `listProjectTasksApi(projectId, { size: 100, sortBy: 'position', sortDir: 'asc' })` and groups cards into `TODO`, `IN_PROGRESS`, `IN_REVIEW`, and `DONE`.
2. **Drag-and-Drop (`@dnd-kit`)**: Configured with `PointerSensor` (`distance: 6`), `TouchSensor` (`delay: 180`), `KeyboardSensor`, and `closestCorners` collision detection.
3. **Optimistic Mutation & Rollback**:
   - `onMutate`: cancels outbound project task queries, snapshots previous cache (`previousQueries`), computes client-side fractional/midpoint `position`, updates column & order synchronously, and announces move to `aria-live="polite"`.
   - `onError`: restores `previousQueries` snapshot cleanly and displays an explanatory toast (`409` stale version conflict or server rejection).
   - `onSettled`: invalidates `['tasks']`, `['projects']`, and `['dashboard']`.
4. **RBAC Guard**: When `currentUserRole === 'VIEWER'` or the project is `ARCHIVED`, `canWrite` is `false`: drag handles (`useSortable({ disabled: true })`), card action menus, and column `+` buttons are omitted cleanly while backend `PATCH /api/v1/tasks/{taskId}/move` enforces `TASK_WRITE` (`403` otherwise).

---

## 5. Keyboard Shortcuts & Global Command Palette

| Shortcut | Action |
|---|---|
| `Ctrl + K` (Windows/Linux) / `Cmd + K` (macOS) | Toggle `CommandPalette` (debounced `250ms` workspace task search, project search, page navigation, quick-create task/project, workspace switching) |
| `ArrowUp` / `ArrowDown` + `Enter` | Navigate and execute active item inside `CommandPalette` |
| `Escape` | Close active `CommandPalette`, `TaskDetailDrawer`, profile dropdown, or mobile navigation drawer |
| `Space` / `Enter` + Arrow Keys | Reorder/move Kanban cards via `@dnd-kit` `KeyboardSensor` |
