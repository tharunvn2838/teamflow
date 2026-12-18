import { useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckSquare, ChevronLeft, ChevronRight, Search } from 'lucide-react'
import { useSearchParams } from 'react-router-dom'
import { toast } from 'sonner'
import { listAssignedToMeApi, updateTaskStatusApi } from '@/lib/api/tasks'
import { listProjectsApi } from '@/lib/api/projects'
import { extractApiErrorMessage } from '@/lib/api/client'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { PageHeader } from '@/components/shared/PageHeader'
import { PriorityBadge } from '@/features/tasks/TaskBadges'
import { TaskDetailDrawer } from '@/features/tasks/TaskDetailDrawer'
import type { TaskPriority, TaskStatus } from '@/types/api'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'

type MyTasksTab = 'all' | 'today' | 'upcoming' | 'overdue' | 'completed'

function isoDateOffset(days: number): string {
  const d = new Date()
  d.setDate(d.getDate() + days)
  return d.toISOString().slice(0, 10)
}

export function MyTasksPage() {
  const queryClient = useQueryClient()
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)
  const [searchParams, setSearchParams] = useSearchParams()

  const [tab, setTab] = useState<MyTasksTab>('all')
  const [scopeCurrentWorkspace, setScopeCurrentWorkspace] = useState(true)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<TaskStatus | ''>('')
  const [priorityFilter, setPriorityFilter] = useState<TaskPriority | ''>('')
  const [projectFilter, setProjectFilter] = useState('')
  const [sortBy, setSortBy] = useState('dueDate')
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('asc')
  const [page, setPage] = useState(0)

  const selectedTaskId = searchParams.get('task')
  const scopedWsId = scopeCurrentWorkspace && activeWorkspaceId ? activeWorkspaceId : undefined

  const today = isoDateOffset(0)
  const yesterday = isoDateOffset(-1)
  const nextWeek = isoDateOffset(7)

  const queryParams = useMemo(() => {
    let effectiveStatus: TaskStatus | '' = statusFilter
    let dueFrom: string | undefined
    let dueTo: string | undefined

    if (tab === 'today') {
      dueFrom = today
      dueTo = today
    } else if (tab === 'upcoming') {
      dueFrom = today
      dueTo = nextWeek
    } else if (tab === 'overdue') {
      dueTo = yesterday
    } else if (tab === 'completed') {
      effectiveStatus = 'DONE'
    }

    return {
      workspaceId: scopedWsId,
      search,
      status: effectiveStatus,
      priority: priorityFilter,
      dueFrom,
      dueTo,
      sortBy,
      sortDir,
      page,
      size: 20,
    }
  }, [
    tab,
    scopedWsId,
    search,
    statusFilter,
    priorityFilter,
    sortBy,
    sortDir,
    page,
    today,
    yesterday,
    nextWeek,
  ])

  const tasksQuery = useQuery({
    queryKey: ['tasks', 'assigned-to-me', queryParams],
    queryFn: () => listAssignedToMeApi(queryParams),
  })

  const projectsQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, false],
    queryFn: () => listProjectsApi(activeWorkspaceId!, false),
    enabled: Boolean(activeWorkspaceId),
  })

  const quickStatusMutation = useMutation({
    mutationFn: ({ taskId, status }: { taskId: string; status: TaskStatus }) =>
      updateTaskStatusApi(taskId, status),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      toast.success('Task status updated')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const taskPage = tasksQuery.data
  const visibleItems = useMemo(() => {
    const base = taskPage?.items || []
    return base.filter((item) => {
      if (tab === 'overdue' && item.status === 'DONE') return false
      if (projectFilter && item.projectId !== projectFilter) return false
      return true
    })
  }, [taskPage, tab, projectFilter])

  const tabs: { id: MyTasksTab; label: string }[] = [
    { id: 'all', label: 'All' },
    { id: 'today', label: 'Due Today' },
    { id: 'upcoming', label: 'Upcoming' },
    { id: 'overdue', label: 'Overdue' },
    { id: 'completed', label: 'Completed' },
  ]

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <PageHeader
        title="My Tasks"
        description="Tasks assigned directly to your account across authorized workspaces."
        actions={
          activeWorkspaceId ? (
            <label className="flex items-center gap-2 rounded-md border bg-card px-3 py-1.5 text-xs">
              <input
                type="checkbox"
                checked={scopeCurrentWorkspace}
                onChange={(e) => {
                  setScopeCurrentWorkspace(e.target.checked)
                  setPage(0)
                }}
                className="h-3.5 w-3.5 accent-primary"
              />
              Active workspace only
            </label>
          ) : undefined
        }
      />

      <div className="flex flex-wrap gap-1.5 rounded-lg border bg-card p-1">
        {tabs.map((t) => (
          <button
            key={t.id}
            type="button"
            onClick={() => {
              setTab(t.id)
              setPage(0)
            }}
            className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
              tab === t.id
                ? 'bg-primary text-primary-foreground'
                : 'text-muted-foreground hover:bg-muted hover:text-foreground'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      <Card>
        <CardContent className="grid gap-3 pt-6 sm:grid-cols-2 lg:grid-cols-5">
          <div className="relative lg:col-span-2">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" />
            <Input
              value={search}
              onChange={(e) => {
                setSearch(e.target.value)
                setPage(0)
              }}
              placeholder="Search my tasks..."
              className="pl-9"
            />
          </div>

          <Select
            aria-label="Filter status"
            value={statusFilter}
            disabled={tab === 'completed'}
            onChange={(e) => {
              setStatusFilter(e.target.value as TaskStatus | '')
              setPage(0)
            }}
          >
            <option value="">All Statuses</option>
            <option value="TODO">To Do</option>
            <option value="IN_PROGRESS">In Progress</option>
            <option value="IN_REVIEW">In Review</option>
            <option value="DONE">Done</option>
          </Select>

          <Select
            aria-label="Filter priority"
            value={priorityFilter}
            onChange={(e) => {
              setPriorityFilter(e.target.value as TaskPriority | '')
              setPage(0)
            }}
          >
            <option value="">All Priorities</option>
            <option value="URGENT">Urgent</option>
            <option value="HIGH">High</option>
            <option value="MEDIUM">Medium</option>
            <option value="LOW">Low</option>
          </Select>

          <Select
            aria-label="Filter project"
            value={projectFilter}
            onChange={(e) => setProjectFilter(e.target.value)}
          >
            <option value="">All Projects</option>
            {(projectsQuery.data || []).map((p) => (
              <option key={p.id} value={p.id}>
                {p.projectKey} · {p.name}
              </option>
            ))}
          </Select>

          <div className="flex justify-end sm:col-span-2 lg:col-span-5">
            <Select
              aria-label="Sort my tasks"
              value={`${sortBy}:${sortDir}`}
              onChange={(e) => {
                const [sb, sd] = e.target.value.split(':')
                setSortBy(sb)
                setSortDir(sd as 'asc' | 'desc')
                setPage(0)
              }}
              className="w-48"
            >
              <option value="dueDate:asc">Due Date (Soonest)</option>
              <option value="priority:desc">Highest Priority</option>
              <option value="updatedAt:desc">Recently Updated</option>
              <option value="createdAt:desc">Newest</option>
            </Select>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <CheckSquare className="h-4 w-4 text-primary" />
            Assigned Tasks ({taskPage?.totalElements ?? 0})
          </CardTitle>
          <CardDescription>Click a task title to open the Task Details panel.</CardDescription>
        </CardHeader>
        <CardContent>
          {tasksQuery.isLoading ? (
            <div className="space-y-2">
              {[1, 2, 3].map((i) => (
                <Skeleton key={i} className="h-14 w-full" />
              ))}
            </div>
          ) : visibleItems.length === 0 ? (
            <div className="py-10 text-center text-sm text-muted-foreground">
              No tasks match your current filters.
            </div>
          ) : (
            <>
              <div className="space-y-2">
                {visibleItems.map((t) => (
                  <div
                    key={t.id}
                    className="flex flex-wrap items-center justify-between gap-3 rounded-lg border p-3 text-sm"
                  >
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <Badge variant="outline" className="font-mono text-[11px]">
                          {t.taskKey}
                        </Badge>
                        <button
                          type="button"
                          onClick={() => setSearchParams({ task: t.id })}
                          className="truncate font-medium hover:text-primary hover:underline"
                        >
                          {t.title}
                        </button>
                        {t.overdue && <Badge variant="destructive">Overdue</Badge>}
                      </div>
                      <p className="mt-1 text-xs text-muted-foreground">
                        {t.projectName} · Due: {t.dueDate || 'None'}
                      </p>
                    </div>

                    <div className="flex items-center gap-2">
                      <PriorityBadge priority={t.priority} />
                      <Select
                        aria-label={`Status for ${t.taskKey}`}
                        value={t.status}
                        onChange={(e) =>
                          quickStatusMutation.mutate({
                            taskId: t.id,
                            status: e.target.value as TaskStatus,
                          })
                        }
                        className="h-8 w-32 text-xs"
                      >
                        <option value="TODO">To Do</option>
                        <option value="IN_PROGRESS">In Progress</option>
                        <option value="IN_REVIEW">In Review</option>
                        <option value="DONE">Done</option>
                      </Select>
                    </div>
                  </div>
                ))}
              </div>

              {taskPage && (
                <div className="mt-4 flex items-center justify-between border-t pt-4 text-xs text-muted-foreground">
                  <span>
                    Page {taskPage.page + 1} of {Math.max(1, taskPage.totalPages)}
                  </span>
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={taskPage.first}
                      onClick={() => setPage((p) => Math.max(0, p - 1))}
                    >
                      <ChevronLeft className="h-4 w-4" />
                      Previous
                    </Button>
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={taskPage.last}
                      onClick={() => setPage((p) => p + 1)}
                    >
                      Next
                      <ChevronRight className="h-4 w-4" />
                    </Button>
                  </div>
                </div>
              )}
            </>
          )}
        </CardContent>
      </Card>

      <TaskDetailDrawer
        taskId={selectedTaskId}
        onClose={() => {
          searchParams.delete('task')
          setSearchParams(searchParams)
        }}
        canWrite={true}
      />
    </div>
  )
}
