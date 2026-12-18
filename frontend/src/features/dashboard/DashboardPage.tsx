import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  FolderKanban,
  Layers,
  ListChecks,
  Plus,
  RefreshCw,
  Server,
  UserCheck,
} from 'lucide-react'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { useUiStore } from '@/stores/uiStore'
import { getDashboardSummaryApi } from '@/lib/api/dashboard'
import { getWorkspaceApi } from '@/lib/api/workspaces'
import { fetchSystemHealth } from '@/lib/api/health'
import { CreateWorkspaceDialog } from '@/features/workspaces/CreateWorkspaceDialog'
import { ProjectFormDialog } from '@/features/projects/ProjectFormDialog'
import { PriorityBadge, ProjectStatusBadge, TaskStatusBadge } from '@/features/tasks/TaskBadges'
import { TaskDetailDrawer } from '@/features/tasks/TaskDetailDrawer'
import { EmptyState } from '@/components/shared/EmptyState'
import { PageHeader } from '@/components/shared/PageHeader'
import { UserAvatar } from '@/components/shared/UserAvatar'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'

function getGreeting(): string {
  const hour = new Date().getHours()
  if (hour < 12) return 'Good morning'
  if (hour < 17) return 'Good afternoon'
  return 'Good evening'
}

export function DashboardPage() {
  const user = useAuthStore((s) => s.user)
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)
  const setQuickCreateTaskOpen = useUiStore((s) => s.setQuickCreateTaskOpen)
  const [searchParams, setSearchParams] = useSearchParams()
  const [createWorkspaceOpen, setCreateWorkspaceOpen] = useState(false)
  const [createProjectOpen, setCreateProjectOpen] = useState(false)

  const selectedTaskId = searchParams.get('task')

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId],
    queryFn: () => getWorkspaceApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const dashboardQuery = useQuery({
    queryKey: ['dashboard', activeWorkspaceId],
    queryFn: () => getDashboardSummaryApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const healthQuery = useQuery({
    queryKey: ['system-health'],
    queryFn: fetchSystemHealth,
    retry: 1,
  })

  const workspace = workspaceQuery.data
  const summary = dashboardQuery.data
  const myRole = workspace?.currentUserRole
  const canManageProjects = myRole === 'OWNER' || myRole === 'ADMIN'
  const canWriteTasks = myRole === 'OWNER' || myRole === 'ADMIN' || myRole === 'MEMBER'

  const openTaskDrawer = (taskId: string) => {
    setSearchParams({ task: taskId })
  }

  const closeTaskDrawer = () => {
    searchParams.delete('task')
    setSearchParams(searchParams)
  }

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <PageHeader
        title={`${getGreeting()}, ${user?.fullName?.split(' ')[0] || 'there'}`}
        description={
          workspace
            ? `Workspace overview for ${workspace.name}.`
            : 'Create or join a workspace to start organizing projects and tasks.'
        }
        badge={
          workspace ? <Badge variant="secondary">{workspace.currentUserRole}</Badge> : undefined
        }
        actions={
          activeWorkspaceId ? (
            <>
              {canManageProjects && (
                <Button variant="outline" onClick={() => setCreateProjectOpen(true)}>
                  <Plus className="h-4 w-4" />
                  New Project
                </Button>
              )}
              {canWriteTasks && (
                <Button onClick={() => setQuickCreateTaskOpen(true)}>
                  <Plus className="h-4 w-4" />
                  New Task
                </Button>
              )}
            </>
          ) : (
            <Button onClick={() => setCreateWorkspaceOpen(true)}>
              <Plus className="h-4 w-4" />
              Create Workspace
            </Button>
          )
        }
      />

      {!activeWorkspaceId ? (
        <EmptyState
          icon={Layers}
          title="No workspace selected"
          description="Create your first collaborative workspace or accept a pending invitation to view projects, tasks, and Kanban boards."
          action={
            <div className="flex flex-wrap justify-center gap-2">
              <Button onClick={() => setCreateWorkspaceOpen(true)}>
                <Plus className="h-4 w-4" />
                Create Workspace
              </Button>
              <Button asChild variant="outline">
                <Link to="/workspaces">View Invitations</Link>
              </Button>
            </div>
          }
        />
      ) : dashboardQuery.isLoading ? (
        <div className="space-y-6">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
            {[1, 2, 3, 4, 5].map((i) => (
              <Card key={i}>
                <CardHeader className="pb-2">
                  <Skeleton className="h-4 w-24" />
                </CardHeader>
                <CardContent>
                  <Skeleton className="h-8 w-14" />
                </CardContent>
              </Card>
            ))}
          </div>
          <div className="grid gap-6 lg:grid-cols-2">
            <Skeleton className="h-64 w-full rounded-xl" />
            <Skeleton className="h-64 w-full rounded-xl" />
          </div>
        </div>
      ) : dashboardQuery.isError ? (
        <Card className="border-destructive/40 bg-destructive/5">
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-destructive">
              <AlertCircle className="h-5 w-5" />
              Unable to Load Dashboard Summary
            </CardTitle>
            <CardDescription>
              Check your connection and retry loading workspace metrics.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <Button size="sm" variant="outline" onClick={() => void dashboardQuery.refetch()}>
              <RefreshCw className="h-4 w-4" />
              Retry
            </Button>
          </CardContent>
        </Card>
      ) : summary ? (
        <>
          {/* KPI Metric Cards */}
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <FolderKanban className="h-3.5 w-3.5 text-primary" />
                  Active Projects
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">{summary.activeProjects}</p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <ListChecks className="h-3.5 w-3.5 text-primary" />
                  Total Tasks
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">{summary.totalTasks}</p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <UserCheck className="h-3.5 w-3.5 text-primary" />
                  Assigned to Me
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">{summary.assignedToMe}</p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600" />
                  Completed
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">{summary.completedTasks}</p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <AlertTriangle className="h-3.5 w-3.5 text-destructive" />
                  Overdue
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p
                  className={`text-2xl font-semibold ${
                    summary.overdueTasks > 0 ? 'text-destructive' : ''
                  }`}
                >
                  {summary.overdueTasks}
                </p>
              </CardContent>
            </Card>
          </div>

          {/* Upcoming Deadlines + Project Progress */}
          <div className="grid gap-6 lg:grid-cols-2">
            <Card>
              <CardHeader className="flex flex-row items-center justify-between space-y-0">
                <div>
                  <CardTitle className="flex items-center gap-2 text-base">
                    <CalendarClock className="h-4 w-4 text-primary" />
                    Upcoming Deadlines (Next 7 Days)
                  </CardTitle>
                  <CardDescription>Open tasks approaching their due date.</CardDescription>
                </div>
                <Button asChild variant="ghost" size="sm">
                  <Link to="/my-tasks">My Tasks</Link>
                </Button>
              </CardHeader>
              <CardContent>
                {summary.upcomingDeadlines.length === 0 ? (
                  <p className="py-6 text-center text-sm text-muted-foreground">
                    No tasks due in the next 7 days.
                  </p>
                ) : (
                  <div className="space-y-2">
                    {summary.upcomingDeadlines.map((t) => (
                      <button
                        key={t.id}
                        type="button"
                        onClick={() => openTaskDrawer(t.id)}
                        className="flex w-full items-center justify-between gap-3 rounded-lg border px-3 py-2 text-left text-sm transition-colors hover:bg-muted/50"
                      >
                        <div className="min-w-0">
                          <div className="flex items-center gap-2">
                            <span className="font-mono text-xs text-muted-foreground">
                              {t.taskKey}
                            </span>
                            <span className="truncate font-medium">{t.title}</span>
                          </div>
                          <p className="mt-0.5 text-xs text-muted-foreground">
                            {t.projectName} · Due {t.dueDate}
                          </p>
                        </div>
                        <PriorityBadge priority={t.priority} />
                      </button>
                    ))}
                  </div>
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex flex-row items-center justify-between space-y-0">
                <div>
                  <CardTitle className="flex items-center gap-2 text-base">
                    <FolderKanban className="h-4 w-4 text-primary" />
                    Project Progress
                  </CardTitle>
                  <CardDescription>Completion across active workspace projects.</CardDescription>
                </div>
                <Button asChild variant="ghost" size="sm">
                  <Link to="/projects">All Projects</Link>
                </Button>
              </CardHeader>
              <CardContent>
                {summary.projects.length === 0 ? (
                  <p className="py-6 text-center text-sm text-muted-foreground">
                    No active projects in this workspace yet.
                  </p>
                ) : (
                  <div className="space-y-3">
                    {summary.projects.map((p) => {
                      const pct =
                        p.totalTasks > 0 ? Math.round((p.completedTasks / p.totalTasks) * 100) : 0
                      return (
                        <Link
                          key={p.id}
                          to={`/projects/${p.id}`}
                          className="block rounded-lg border p-3 transition-colors hover:bg-muted/40"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <div className="flex min-w-0 items-center gap-2">
                              <Badge variant="outline" className="font-mono text-[10px]">
                                {p.projectKey}
                              </Badge>
                              <span className="truncate text-sm font-medium">{p.name}</span>
                            </div>
                            <ProjectStatusBadge status={p.status} />
                          </div>
                          <div className="mt-2 flex items-center gap-3">
                            <div className="h-1.5 flex-1 overflow-hidden rounded-full bg-muted">
                              <div
                                className="h-full bg-primary transition-all"
                                style={{ width: `${pct}%` }}
                              />
                            </div>
                            <span className="text-xs text-muted-foreground">
                              {p.completedTasks}/{p.totalTasks} ({pct}%)
                            </span>
                          </div>
                        </Link>
                      )
                    })}
                  </div>
                )}
              </CardContent>
            </Card>
          </div>

          {/* Recently Updated Tasks */}
          <Card>
            <CardHeader className="flex flex-row items-center justify-between space-y-0">
              <div>
                <CardTitle className="text-base">Recently Updated Tasks</CardTitle>
                <CardDescription>Latest task changes across {workspace?.name}.</CardDescription>
              </div>
              <Button asChild variant="ghost" size="sm">
                <Link to="/board">Open Kanban Board</Link>
              </Button>
            </CardHeader>
            <CardContent>
              {summary.recentlyUpdatedTasks.length === 0 ? (
                <p className="py-6 text-center text-sm text-muted-foreground">
                  No tasks have been created in this workspace yet.
                </p>
              ) : (
                <div className="divide-y rounded-lg border">
                  {summary.recentlyUpdatedTasks.map((t) => (
                    <button
                      key={t.id}
                      type="button"
                      onClick={() => openTaskDrawer(t.id)}
                      className="flex w-full flex-wrap items-center justify-between gap-3 px-3.5 py-2.5 text-left text-sm transition-colors hover:bg-muted/40"
                    >
                      <div className="flex min-w-0 items-center gap-2.5">
                        <UserAvatar name={t.assigneeName} size="xs" />
                        <span className="font-mono text-xs text-muted-foreground">{t.taskKey}</span>
                        <span className="truncate font-medium">{t.title}</span>
                      </div>
                      <div className="flex items-center gap-2">
                        <TaskStatusBadge status={t.status} />
                        <PriorityBadge priority={t.priority} />
                      </div>
                    </button>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>
        </>
      ) : null}

      {/* Compact System Health Footer */}
      {healthQuery.data?.data && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border bg-card/60 px-4 py-2.5 text-xs text-muted-foreground">
          <span className="flex items-center gap-2">
            <Server className="h-3.5 w-3.5 text-primary" />
            System: {healthQuery.data.data.service} ({healthQuery.data.data.status}) ·{' '}
            {healthQuery.data.data.database.product} (Flyway v
            {healthQuery.data.data.database.flywaySchemaVersion})
          </span>
          <Badge variant="success">Operational</Badge>
        </div>
      )}

      <CreateWorkspaceDialog open={createWorkspaceOpen} onOpenChange={setCreateWorkspaceOpen} />

      {activeWorkspaceId && (
        <ProjectFormDialog
          open={createProjectOpen}
          onOpenChange={setCreateProjectOpen}
          workspaceId={activeWorkspaceId}
          members={[]}
        />
      )}

      <TaskDetailDrawer
        taskId={selectedTaskId}
        onClose={closeTaskDrawer}
        canWrite={canWriteTasks}
      />
    </div>
  )
}
