import { useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Calendar as CalendarIcon, ChevronLeft, ChevronRight, Flag, Plus } from 'lucide-react'
import { toast } from 'sonner'
import { listProjectsApi } from '@/lib/api/projects'
import { getWorkspaceApi, listMembersApi } from '@/lib/api/workspaces'
import { getWorkspaceCalendarApi, updateTaskDueDateApi } from '@/lib/api/collaboration'
import { extractApiErrorMessage } from '@/lib/api/client'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { TaskDetailDrawer } from '@/features/tasks/TaskDetailDrawer'
import { QuickCreateTaskDialog } from '@/features/tasks/QuickCreateTaskDialog'
import { PriorityBadge, TaskStatusBadge } from '@/features/tasks/TaskBadges'
import { UserAvatar } from '@/components/shared/UserAvatar'
import { EmptyState } from '@/components/shared/EmptyState'
import { PageHeader } from '@/components/shared/PageHeader'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import type { MilestoneItem, TaskItem, TaskPriority, TaskStatus } from '@/types/api'

type CalendarViewMode = 'month' | 'week' | 'agenda'

function toYmd(date: Date): string {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

function addDays(date: Date, days: number): Date {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() + days)
}

function addMonths(date: Date, months: number): Date {
  return new Date(date.getFullYear(), date.getMonth() + months, 1)
}

function startOfWeekMonday(date: Date): Date {
  const day = date.getDay()
  const diff = day === 0 ? -6 : 1 - day
  return addDays(date, diff)
}

function getTodayInTimezone(tz?: string): string {
  try {
    return new Intl.DateTimeFormat('en-CA', {
      timeZone: tz || 'UTC',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
    }).format(new Date())
  } catch {
    return toYmd(new Date())
  }
}

export function CalendarPage() {
  const queryClient = useQueryClient()
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)
  const userTimezone = useAuthStore((s) => s.user?.timezone || 'UTC')
  const [searchParams, setSearchParams] = useSearchParams()

  const [viewMode, setViewMode] = useState<CalendarViewMode>('month')
  const [cursorDate, setCursorDate] = useState<Date>(() => {
    const todayStr = getTodayInTimezone(userTimezone)
    const [y, m, d] = todayStr.split('-').map(Number)
    return new Date(y, m - 1, d)
  })
  const [projectFilter, setProjectFilter] = useState('')
  const [assigneeFilter, setAssigneeFilter] = useState('')
  const [statusFilter, setStatusFilter] = useState<TaskStatus | ''>('')
  const [priorityFilter, setPriorityFilter] = useState<TaskPriority | ''>('')
  const [createForDate, setCreateForDate] = useState<string | null>(null)

  const selectedTaskId = searchParams.get('task')

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId],
    queryFn: () => getWorkspaceApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const projectsQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, false],
    queryFn: () => listProjectsApi(activeWorkspaceId!, false),
    enabled: Boolean(activeWorkspaceId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'members'],
    queryFn: () => listMembersApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const range = useMemo(() => {
    if (viewMode === 'week') {
      const start = startOfWeekMonday(cursorDate)
      const end = addDays(start, 6)
      return { start, end, from: toYmd(start), to: toYmd(end) }
    }
    if (viewMode === 'agenda') {
      const start = new Date(cursorDate.getFullYear(), cursorDate.getMonth(), cursorDate.getDate())
      const end = addDays(start, 29)
      return { start, end, from: toYmd(start), to: toYmd(end) }
    }
    const monthStart = new Date(cursorDate.getFullYear(), cursorDate.getMonth(), 1)
    const monthEnd = new Date(cursorDate.getFullYear(), cursorDate.getMonth() + 1, 0)
    const gridStart = startOfWeekMonday(monthStart)
    const gridEnd = addDays(startOfWeekMonday(monthEnd), 6)
    return {
      start: gridStart,
      end: gridEnd,
      from: toYmd(gridStart),
      to: toYmd(gridEnd),
    }
  }, [cursorDate, viewMode])

  const calendarQuery = useQuery({
    queryKey: [
      'calendar',
      activeWorkspaceId,
      range.from,
      range.to,
      projectFilter,
      assigneeFilter,
      statusFilter,
      priorityFilter,
    ],
    queryFn: () =>
      getWorkspaceCalendarApi(activeWorkspaceId!, {
        from: range.from,
        to: range.to,
        projectId: projectFilter || undefined,
        assigneeId: assigneeFilter || undefined,
        status: statusFilter,
        priority: priorityFilter,
      }),
    enabled: Boolean(activeWorkspaceId),
  })

  const rescheduleMutation = useMutation({
    mutationFn: ({ task, dueDate }: { task: TaskItem; dueDate: string | null }) =>
      updateTaskDueDateApi(task.id, dueDate, task.version),
    onSuccess: () => {
      toast.success('Due date rescheduled')
      void queryClient.invalidateQueries({ queryKey: ['calendar'] })
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const myRole = workspaceQuery.data?.currentUserRole
  const canWrite = myRole === 'OWNER' || myRole === 'ADMIN' || myRole === 'MEMBER'
  const todayStr = getTodayInTimezone(userTimezone)

  const days = useMemo(() => {
    const out: Date[] = []
    let cur = new Date(range.start.getTime())
    while (cur <= range.end) {
      out.push(cur)
      cur = addDays(cur, 1)
    }
    return out
  }, [range])

  const { tasksByDay, milestonesByDay } = useMemo(() => {
    const tMap = new Map<string, TaskItem[]>()
    const mMap = new Map<string, MilestoneItem[]>()
    for (const t of calendarQuery.data?.tasks || []) {
      if (!t.dueDate) continue
      const arr = tMap.get(t.dueDate) || []
      arr.push(t)
      tMap.set(t.dueDate, arr)
    }
    for (const m of calendarQuery.data?.milestones || []) {
      const arr = mMap.get(m.targetDate) || []
      arr.push(m)
      mMap.set(m.targetDate, arr)
    }
    return { tasksByDay: tMap, milestonesByDay: mMap }
  }, [calendarQuery.data])

  const stepPeriod = (direction: -1 | 1) => {
    if (viewMode === 'month') {
      setCursorDate((d) => addMonths(d, direction))
    } else if (viewMode === 'week') {
      setCursorDate((d) => addDays(d, direction * 7))
    } else {
      setCursorDate((d) => addDays(d, direction * 30))
    }
  }

  const jumpToday = () => {
    const [y, m, d] = getTodayInTimezone(userTimezone).split('-').map(Number)
    setCursorDate(new Date(y, m - 1, d))
  }

  const openTaskDrawer = (taskId: string) => {
    const next = new URLSearchParams(searchParams)
    next.set('task', taskId)
    setSearchParams(next)
  }

  const closeTaskDrawer = () => {
    const next = new URLSearchParams(searchParams)
    next.delete('task')
    setSearchParams(next)
  }

  if (!activeWorkspaceId) {
    return (
      <EmptyState
        icon={CalendarIcon}
        title="No workspace selected"
        description="Select a workspace to view scheduled tasks and project milestones."
        action={
          <Button asChild>
            <Link to="/workspaces">Go to Workspaces</Link>
          </Button>
        }
      />
    )
  }

  const headerPeriodLabel =
    viewMode === 'month'
      ? cursorDate.toLocaleDateString(undefined, { month: 'long', year: 'numeric' })
      : `${range.from} to ${range.to}`

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <PageHeader
        title="Calendar"
        description={`Task deadlines and milestones (${userTimezone} date context without UTC shift).`}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <div
              role="tablist"
              aria-label="Calendar view mode"
              className="inline-flex rounded-lg border bg-muted/40 p-1"
            >
              {(
                [
                  { id: 'month', label: 'Month' },
                  { id: 'week', label: 'Week' },
                  { id: 'agenda', label: 'Agenda' },
                ] as const
              ).map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  role="tab"
                  aria-selected={viewMode === tab.id}
                  onClick={() => setViewMode(tab.id)}
                  className={`rounded-md px-3 py-1 text-xs font-medium ${
                    viewMode === tab.id
                      ? 'bg-background text-foreground shadow-sm'
                      : 'text-muted-foreground hover:text-foreground'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>

            {canWrite && (
              <Button size="sm" onClick={() => setCreateForDate(todayStr)}>
                <Plus className="h-4 w-4" />
                Schedule Task
              </Button>
            )}
          </div>
        }
      />

      {/* Navigation & Filter Bar */}
      <Card>
        <CardContent className="space-y-3 pt-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <Button
                variant="outline"
                size="icon"
                onClick={() => stepPeriod(-1)}
                aria-label="Previous period"
              >
                <ChevronLeft className="h-4 w-4" />
              </Button>
              <Button variant="outline" size="sm" onClick={jumpToday}>
                Today
              </Button>
              <Button
                variant="outline"
                size="icon"
                onClick={() => stepPeriod(1)}
                aria-label="Next period"
              >
                <ChevronRight className="h-4 w-4" />
              </Button>
              <span className="ml-2 text-sm font-semibold">{headerPeriodLabel}</span>
            </div>

            <div className="grid w-full gap-2 sm:w-auto sm:grid-cols-4">
              <Select
                aria-label="Filter calendar by project"
                value={projectFilter}
                onChange={(e) => setProjectFilter(e.target.value)}
                className="h-8 text-xs"
              >
                <option value="">All Projects</option>
                {(projectsQuery.data || []).map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.projectKey} · {p.name}
                  </option>
                ))}
              </Select>

              <Select
                aria-label="Filter calendar by assignee"
                value={assigneeFilter}
                onChange={(e) => setAssigneeFilter(e.target.value)}
                className="h-8 text-xs"
              >
                <option value="">All Assignees</option>
                {(membersQuery.data || []).map((m) => (
                  <option key={m.userId} value={m.userId}>
                    {m.fullName}
                  </option>
                ))}
              </Select>

              <Select
                aria-label="Filter calendar by status"
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value as TaskStatus | '')}
                className="h-8 text-xs"
              >
                <option value="">All Statuses</option>
                <option value="TODO">To Do</option>
                <option value="IN_PROGRESS">In Progress</option>
                <option value="IN_REVIEW">In Review</option>
                <option value="DONE">Done</option>
              </Select>

              <Select
                aria-label="Filter calendar by priority"
                value={priorityFilter}
                onChange={(e) => setPriorityFilter(e.target.value as TaskPriority | '')}
                className="h-8 text-xs"
              >
                <option value="">All Priorities</option>
                <option value="URGENT">URGENT</option>
                <option value="HIGH">HIGH</option>
                <option value="MEDIUM">MEDIUM</option>
                <option value="LOW">LOW</option>
              </Select>
            </div>
          </div>
        </CardContent>
      </Card>

      {/* Main Calendar Views */}
      {calendarQuery.isLoading ? (
        <Skeleton className="h-[460px] w-full rounded-xl" />
      ) : viewMode === 'month' || viewMode === 'week' ? (
        <div className="overflow-x-auto rounded-xl border bg-card">
          <div className="min-w-[760px]">
            <div className="grid grid-cols-7 border-b bg-muted/40 text-center text-xs font-semibold text-muted-foreground">
              {['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].map((d) => (
                <div key={d} className="py-2.5">
                  {d}
                </div>
              ))}
            </div>

            <div className="grid grid-cols-7 divide-x divide-y">
              {days.map((day) => {
                const key = toYmd(day)
                const isToday = key === todayStr
                const inCurrentMonth = day.getMonth() === cursorDate.getMonth()
                const dayTasks = tasksByDay.get(key) || []
                const dayMilestones = milestonesByDay.get(key) || []

                return (
                  <div
                    key={key}
                    className={`flex flex-col p-2 ${
                      viewMode === 'week' ? 'min-h-[260px]' : 'min-h-[125px]'
                    } ${
                      viewMode === 'month' && !inCurrentMonth
                        ? 'bg-muted/20 text-muted-foreground/70'
                        : ''
                    } ${isToday ? 'bg-primary/5' : ''}`}
                  >
                    <div className="mb-1.5 flex items-center justify-between">
                      <span
                        className={`inline-flex h-6 w-6 items-center justify-center rounded-full text-xs font-medium ${
                          isToday ? 'bg-primary text-primary-foreground' : ''
                        }`}
                      >
                        {day.getDate()}
                      </span>
                      {canWrite && (
                        <button
                          type="button"
                          onClick={() => setCreateForDate(key)}
                          aria-label={`Schedule task for ${key}`}
                          className="rounded p-0.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                        >
                          <Plus className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>

                    <div className="space-y-1 overflow-y-auto">
                      {dayMilestones.map((m) => (
                        <Link
                          key={m.id}
                          to={`/projects/${m.projectId}`}
                          className="flex items-center gap-1 rounded border border-violet-500/30 bg-violet-500/10 px-1.5 py-1 text-[11px] font-medium text-violet-700 dark:text-violet-300"
                          title={`Milestone: ${m.title}`}
                        >
                          <Flag className="h-3 w-3 shrink-0" />
                          <span className="truncate">{m.title}</span>
                        </Link>
                      ))}

                      {dayTasks.map((t) => (
                        <div
                          key={t.id}
                          className={`rounded border px-1.5 py-1 text-[11px] transition-colors ${
                            t.overdue
                              ? 'border-destructive/40 bg-destructive/10'
                              : 'bg-background hover:bg-muted/50'
                          }`}
                        >
                          <button
                            type="button"
                            onClick={() => openTaskDrawer(t.id)}
                            className="flex w-full items-center justify-between gap-1 text-left"
                          >
                            <span className="truncate font-medium">
                              <span className="mr-1 font-mono text-[10px] text-muted-foreground">
                                {t.taskKey}
                              </span>
                              {t.title}
                            </span>
                            {t.assigneeName && <UserAvatar name={t.assigneeName} size="xs" />}
                          </button>

                          {viewMode === 'week' && canWrite && (
                            <div className="mt-1 flex items-center justify-between gap-1 border-t pt-1">
                              <TaskStatusBadge status={t.status} />
                              <Input
                                type="date"
                                aria-label={`Reschedule ${t.taskKey}`}
                                value={t.dueDate || ''}
                                onChange={(e) =>
                                  rescheduleMutation.mutate({
                                    task: t,
                                    dueDate: e.target.value || null,
                                  })
                                }
                                className="h-6 w-28 px-1 text-[10px]"
                              />
                            </div>
                          )}
                        </div>
                      ))}
                    </div>
                  </div>
                )
              })}
            </div>
          </div>
        </div>
      ) : (
        <Card>
          <CardContent className="pt-6">
            {!calendarQuery.data ||
            (calendarQuery.data.tasks.length === 0 &&
              calendarQuery.data.milestones.length === 0) ? (
              <EmptyState
                icon={CalendarIcon}
                title="No scheduled tasks or milestones"
                description={`Nothing falls between ${range.from} and ${range.to} under current filters.`}
              />
            ) : (
              <div className="space-y-4">
                {calendarQuery.data.milestones.length > 0 && (
                  <div className="space-y-2">
                    <h2 className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                      Project Milestones
                    </h2>
                    <div className="divide-y rounded-lg border">
                      {calendarQuery.data.milestones.map((m) => (
                        <Link
                          key={m.id}
                          to={`/projects/${m.projectId}`}
                          className="flex items-center justify-between px-3.5 py-2.5 text-sm hover:bg-muted/40"
                        >
                          <div className="flex items-center gap-2">
                            <Flag className="h-4 w-4 text-violet-500" />
                            <span className="font-medium">{m.title}</span>
                            <Badge variant="outline" className="font-mono text-[10px]">
                              {m.projectKey}
                            </Badge>
                          </div>
                          <span className="text-xs text-muted-foreground">{m.targetDate}</span>
                        </Link>
                      ))}
                    </div>
                  </div>
                )}

                <div className="space-y-2">
                  <h2 className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                    Scheduled Tasks ({calendarQuery.data.tasks.length})
                  </h2>
                  <div className="divide-y rounded-lg border">
                    {calendarQuery.data.tasks.map((t) => (
                      <div
                        key={t.id}
                        className="flex flex-wrap items-center justify-between gap-3 px-3.5 py-2.5 text-sm"
                      >
                        <button
                          type="button"
                          onClick={() => openTaskDrawer(t.id)}
                          className="flex min-w-0 flex-1 items-center gap-2.5 text-left hover:underline"
                        >
                          <UserAvatar name={t.assigneeName} size="xs" />
                          <span className="font-mono text-xs text-muted-foreground">
                            {t.taskKey}
                          </span>
                          <span className="truncate font-medium">{t.title}</span>
                        </button>
                        <div className="flex flex-wrap items-center gap-2">
                          <TaskStatusBadge status={t.status} />
                          <PriorityBadge priority={t.priority} />
                          {canWrite ? (
                            <Input
                              type="date"
                              aria-label={`Reschedule ${t.taskKey}`}
                              value={t.dueDate || ''}
                              onChange={(e) =>
                                rescheduleMutation.mutate({
                                  task: t,
                                  dueDate: e.target.value || null,
                                })
                              }
                              className="h-7 w-32 text-xs"
                            />
                          ) : (
                            <span
                              className={`text-xs ${
                                t.overdue ? 'font-medium text-destructive' : 'text-muted-foreground'
                              }`}
                            >
                              {t.dueDate}
                            </span>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            )}
          </CardContent>
        </Card>
      )}

      <QuickCreateTaskDialog
        open={Boolean(createForDate)}
        onOpenChange={(open) => !open && setCreateForDate(null)}
        defaultProjectId={projectFilter || undefined}
        defaultDueDate={createForDate || ''}
      />

      <TaskDetailDrawer taskId={selectedTaskId} onClose={closeTaskDrawer} canWrite={canWrite} />
    </div>
  )
}
