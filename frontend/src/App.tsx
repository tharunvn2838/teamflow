import { Suspense, lazy, useEffect } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { Toaster } from 'sonner'
import { ErrorBoundary } from '@/components/common/ErrorBoundary'
import { AppShell } from '@/components/layout/AppShell'
import { LoginPage } from '@/features/auth/LoginPage'
import { RegisterPage } from '@/features/auth/RegisterPage'
import { ForgotPasswordPage } from '@/features/auth/ForgotPasswordPage'
import { ResetPasswordPage } from '@/features/auth/ResetPasswordPage'
import { VerifyEmailPage } from '@/features/auth/VerifyEmailPage'
import { ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { PublicOnlyRoute } from '@/features/auth/PublicOnlyRoute'
import { Skeleton } from '@/components/ui/skeleton'
import { performSilentRefresh } from '@/lib/api/client'
import { useAuthStore } from '@/features/auth/authStore'

const DashboardPage = lazy(() =>
  import('@/features/dashboard/DashboardPage').then((m) => ({
    default: m.DashboardPage,
  })),
)
const SystemFoundationPage = lazy(() =>
  import('@/features/health/SystemFoundationPage').then((m) => ({
    default: m.SystemFoundationPage,
  })),
)
const SettingsPage = lazy(() =>
  import('@/features/settings/SettingsPage').then((m) => ({
    default: m.SettingsPage,
  })),
)
const WorkspacesPage = lazy(() =>
  import('@/features/workspaces/WorkspacesPage').then((m) => ({
    default: m.WorkspacesPage,
  })),
)
const WorkspaceSettingsPage = lazy(() =>
  import('@/features/workspaces/WorkspaceSettingsPage').then((m) => ({
    default: m.WorkspaceSettingsPage,
  })),
)
const TeamMembersPage = lazy(() =>
  import('@/features/workspaces/TeamMembersPage').then((m) => ({
    default: m.TeamMembersPage,
  })),
)
const AcceptInvitationPage = lazy(() =>
  import('@/features/workspaces/AcceptInvitationPage').then((m) => ({
    default: m.AcceptInvitationPage,
  })),
)
const ProjectsPage = lazy(() =>
  import('@/features/projects/ProjectsPage').then((m) => ({
    default: m.ProjectsPage,
  })),
)
const ProjectDetailPage = lazy(() =>
  import('@/features/projects/ProjectDetailPage').then((m) => ({
    default: m.ProjectDetailPage,
  })),
)
const KanbanBoardPage = lazy(() =>
  import('@/features/kanban/KanbanBoardPage').then((m) => ({
    default: m.KanbanBoardPage,
  })),
)
const MyTasksPage = lazy(() =>
  import('@/features/tasks/MyTasksPage').then((m) => ({
    default: m.MyTasksPage,
  })),
)
const TaskDirectPage = lazy(() =>
  import('@/features/tasks/TaskDirectPage').then((m) => ({
    default: m.TaskDirectPage,
  })),
)
const CalendarPage = lazy(() =>
  import('@/features/calendar/CalendarPage').then((m) => ({
    default: m.CalendarPage,
  })),
)
const AnalyticsPage = lazy(() =>
  import('@/features/analytics/AnalyticsPage').then((m) => ({
    default: m.AnalyticsPage,
  })),
)
const NotificationsPage = lazy(() =>
  import('@/features/notifications/NotificationsPage').then((m) => ({
    default: m.NotificationsPage,
  })),
)
const ActivityPage = lazy(() =>
  import('@/features/activity/ActivityPage').then((m) => ({
    default: m.ActivityPage,
  })),
)

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      refetchOnWindowFocus: false,
      staleTime: 30_000,
    },
  },
})

function AuthBootstrapper({ children }: { children: React.ReactNode }) {
  const isInitialized = useAuthStore((s) => s.isInitialized)

  useEffect(() => {
    if (!isInitialized) {
      void performSilentRefresh()
    }
  }, [isInitialized])

  return <>{children}</>
}

function RouteFallback() {
  return (
    <div className="mx-auto max-w-6xl space-y-4">
      <Skeleton className="h-9 w-56" />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Skeleton className="h-24 w-full rounded-xl" />
        <Skeleton className="h-24 w-full rounded-xl" />
        <Skeleton className="h-24 w-full rounded-xl" />
        <Skeleton className="h-24 w-full rounded-xl" />
      </div>
      <Skeleton className="h-64 w-full rounded-xl" />
    </div>
  )
}

export function App() {
  return (
    <ErrorBoundary>
      <QueryClientProvider client={queryClient}>
        <BrowserRouter>
          <AuthBootstrapper>
            <Suspense fallback={<RouteFallback />}>
              <Routes>
                {/* Public Auth Routes */}
                <Route element={<PublicOnlyRoute />}>
                  <Route path="/login" element={<LoginPage />} />
                  <Route path="/register" element={<RegisterPage />} />
                  <Route path="/forgot-password" element={<ForgotPasswordPage />} />
                  <Route path="/reset-password" element={<ResetPasswordPage />} />
                </Route>
                <Route path="/verify-email" element={<VerifyEmailPage />} />
                <Route path="/invitations/accept" element={<AcceptInvitationPage />} />

                {/* Protected Application Routes */}
                <Route element={<ProtectedRoute />}>
                  <Route element={<AppShell />}>
                    <Route path="/" element={<DashboardPage />} />
                    <Route path="/system-health" element={<SystemFoundationPage />} />
                    <Route path="/settings" element={<SettingsPage />} />
                    <Route path="/my-tasks" element={<MyTasksPage />} />
                    <Route path="/workspaces" element={<WorkspacesPage />} />
                    <Route path="/workspaces/settings" element={<WorkspaceSettingsPage />} />
                    <Route
                      path="/workspaces/:workspaceId/settings"
                      element={<WorkspaceSettingsPage />}
                    />
                    <Route path="/projects" element={<ProjectsPage />} />
                    <Route path="/projects/:projectId" element={<ProjectDetailPage />} />
                    <Route path="/board" element={<KanbanBoardPage />} />
                    <Route path="/tasks/:taskId" element={<TaskDirectPage />} />
                    <Route path="/calendar" element={<CalendarPage />} />
                    <Route path="/analytics" element={<AnalyticsPage />} />
                    <Route path="/activity" element={<ActivityPage />} />
                    <Route path="/notifications" element={<NotificationsPage />} />
                    <Route path="/members" element={<TeamMembersPage />} />
                    <Route path="/dashboard" element={<Navigate to="/" replace />} />
                  </Route>
                </Route>
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </Suspense>
          </AuthBootstrapper>
        </BrowserRouter>
        <Toaster richColors position="top-right" />
      </QueryClientProvider>
    </ErrorBoundary>
  )
}

export default App
