import { useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowLeft,
  CalendarClock,
  ChevronLeft,
  ChevronRight,
  FolderKanban,
  Kanban,
  LayoutGrid,
  List as ListIcon,
  Plus,
  Search,
  Tag,
  Trash2,
  UserPlus,
  Users,
} from 'lucide-react'
import { toast } from 'sonner'
import {
  addProjectMemberApi,
  getProjectApi,
  listProjectMembersApi,
  removeProjectMemberApi,
} from '@/lib/api/projects'
import {
  createLabelApi,
  deleteLabelApi,
  listProjectTasksApi,
  listWorkspaceLabelsApi,
  updateTaskApi,
  updateTaskAssigneeApi,
  updateTaskStatusApi,
} from '@/lib/api/tasks'
import { getWorkspaceApi, listMembersApi } from '@/lib/api/workspaces'
import { extractApiErrorMessage } from '@/lib/api/client'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { useUiStore, type ProjectViewMode } from '@/stores/uiStore'
import { PriorityBadge, ProjectStatusBadge, TaskStatusBadge } from '@/features/tasks/TaskBadges'
import { TaskFormDialog } from '@/features/tasks/TaskFormDialog'
import { TaskDetailDrawer } from '@/features/tasks/TaskDetailDrawer'
import { KanbanBoardView } from '@/features/kanban/KanbanBoardView'
import { ProjectMilestonesPanel } from '@/features/projects/ProjectMilestonesPanel'
import { ActivityTimeline } from '@/features/activity/ActivityTimeline'
import { EmptyState } from '@/components/shared/EmptyState'
import { UserAvatar } from '@/components/shared/UserAvatar'
import type { TaskItem, TaskPriority, TaskStatus } from '@/types/api'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'

const STATUS_DISTRIBUTION_META: Array<{
  status: TaskStatus
  label: string
  barClass: string
}> = [
  { status: 'TODO', label: 'To Do', barClass: 'bg-slate-400 dark:bg-slate-500' },
  { status: 'IN_PROGRESS', label: 'In Progress', barClass: 'bg-blue-500' },
  { status: 'IN_REVIEW', label: 'In Review', barClass: 'bg-amber-500' },
  { status: 'DONE', label: 'Done', barClass: 'bg-emerald-500' },
]

export function ProjectDetailPage() {
  const { projectId } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const queryClient = useQueryClient()
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)
  const projectViewMode = useUiStore((s) => s.projectViewMode)
  const setProjectViewMode = useUiStore((s) => s.setProjectViewMode)

  const selectedTaskId = searchParams.get('task')

  // Search, filter, sort, pagination state (List View)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<TaskStatus | ''>('')
  const [priorityFilter, setPriorityFilter] = useState<TaskPriority | ''>('')
  const [assigneeFilter, setAssigneeFilter] = useState<string>('')
  const [labelFilter, setLabelFilter] = useState<string>('')
  const [dueFrom, setDueFrom] = useState('')
  const [dueTo, setDueTo] = useState('')
  const [sortBy, setSortBy] = useState('createdAt')
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)

  // Dialogs & inline forms
  const [taskFormOpen, setTaskFormOpen] = useState(false)
  const [editingTask, setEditingTask] = useState<TaskItem | null>(null)
  const [quickCreateStatus, setQuickCreateStatus] = useState<TaskStatus>('TODO')
  const [newLabelName, setNewLabelName] = useState('')
  const [newLabelColor, setNewLabelColor] = useState('#6366f1')
  const [selectedNewMemberId, setSelectedNewMemberId] = useState('')

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId],
    queryFn: () => getWorkspaceApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const projectQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, projectId],
    queryFn: () => getProjectApi(activeWorkspaceId!, projectId!),
    enabled: Boolean(activeWorkspaceId && projectId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'members'],
    queryFn: () => listMembersApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const projectMembersQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, projectId, 'members'],
    queryFn: () => listProjectMembersApi(activeWorkspaceId!, projectId!),
    enabled: Boolean(activeWorkspaceId && projectId),
  })

  const labelsQuery = useQuery({
    queryKey: ['labels', activeWorkspaceId],
    queryFn: () => listWorkspaceLabelsApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const tasksQuery = useQuery({
    queryKey: [
      'tasks',
      'project',
      projectId,
      search,
      statusFilter,
      priorityFilter,
      assigneeFilter,
      labelFilter,
      dueFrom,
      dueTo,
      sortBy,
      sortDir,
      page,
      size,
    ],
    queryFn: () =>
      listProjectTasksApi(projectId!, {
        search,
        status: statusFilter,
        priority: priorityFilter,
        unassignedOnly: assigneeFilter === 'UNASSIGNED',
        assigneeId: assigneeFilter && assigneeFilter !== 'UNASSIGNED' ? assigneeFilter : undefined,
        labelIds: labelFilter ? [labelFilter] : undefined,
        dueFrom: dueFrom || undefined,
        dueTo: dueTo || undefined,
        sortBy,
        sortDir,
        page,
        size,
      }),
    enabled: Boolean(projectId && projectViewMode === 'list'),
  })

  const overviewTasksQuery = useQuery({
    queryKey: ['tasks', 'overview', projectId],
    queryFn: () =>
      listProjectTasksApi(projectId!, {
        size: 100,
        page: 0,
        sortBy: 'dueDate',
        sortDir: 'asc',
      }),
    enabled: Boolean(projectId && projectViewMode === 'overview'),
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

  const quickPriorityMutation = useMutation({
    mutationFn: ({ task, priority }: { task: TaskItem; priority: TaskPriority }) =>
      updateTaskApi(task.id, {
        title: task.title,
        description: task.description || '',
        status: task.status,
        priority,
        assigneeId: task.assigneeId,
        dueDate: task.dueDate,
        estimatedMinutes: task.estimatedMinutes,
        labelIds: task.labels.map((l) => l.id),
        version: task.version,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      toast.success('Task priority updated')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const quickAssigneeMutation = useMutation({
    mutationFn: ({ taskId, assigneeId }: { taskId: string; assigneeId: string | null }) =>
      updateTaskAssigneeApi(taskId, assigneeId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      toast.success('Task assignee updated')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const createLabelMutation = useMutation({
    mutationFn: () =>
      createLabelApi(activeWorkspaceId!, {
        name: newLabelName.trim(),
        color: newLabelColor,
      }),
    onSuccess: () => {
      setNewLabelName('')
      void queryClient.invalidateQueries({ queryKey: ['labels', activeWorkspaceId] })
      toast.success('Label created')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const deleteLabelMutation = useMutation({
    mutationFn: (labelId: string) => deleteLabelApi(activeWorkspaceId!, labelId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['labels', activeWorkspaceId] })
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const addProjectMemberMutation = useMutation({
    mutationFn: (userId: string) => addProjectMemberApi(activeWorkspaceId!, projectId!, userId),
    onSuccess: () => {
      setSelectedNewMemberId('')
      void queryClient.invalidateQueries({
        queryKey: ['projects', activeWorkspaceId, projectId, 'members'],
      })
      toast.success('Project member assigned')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const removeProjectMemberMutation = useMutation({
    mutationFn: (userId: string) => removeProjectMemberApi(activeWorkspaceId!, projectId!, userId),
    onSuccess: () => {
      void queryClient.invalidateQueries({
        queryKey: ['projects', activeWorkspaceId, projectId, 'members'],
      })
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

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

  const workspace = workspaceQuery.data
  const project = projectQuery.data
  const members = membersQuery.data || []
  const projectMembers = projectMembersQuery.data || []
  const labels = labelsQuery.data || []
  const taskPage = tasksQuery.data

  const myRole = workspace?.currentUserRole
  const canWriteTasks =
    (myRole === 'OWNER' || myRole === 'ADMIN' || myRole === 'MEMBER') &&
    project?.status !== 'ARCHIVED'
  const canManageProject = myRole === 'OWNER' || myRole === 'ADMIN'

  const resetFilters = () => {
    setSearch('')
    setStatusFilter('')
    setPriorityFilter('')
    setAssigneeFilter('')
    setLabelFilter('')
    setDueFrom('')
    setDueTo('')
    setPage(0)
  }

  const overviewStats = useMemo(() => {
    const items = overviewTasksQuery.data?.items || []
    const counts: Record<TaskStatus, number> = {
      TODO: 0,
      IN_PROGRESS: 0,
      IN_REVIEW: 0,
      DONE: 0,
    }
    for (const item of items) {
      counts[item.status] += 1
    }
    const upcoming = items.filter((t) => t.dueDate && t.status !== 'DONE').slice(0, 8)
    const sampleTotal = items.length
    return { counts, upcoming, sampleTotal }
  }, [overviewTasksQuery.data])

  if (!activeWorkspaceId || !projectId) {
    return (
      <EmptyState
        icon={FolderKanban}
        title="Project unavailable"
        description="Select an active workspace and project to view board, list, and details."
        action={
          <Button asChild variant="outline">
            <Link to="/projects">Back to Projects</Link>
          </Button>
        }
      />
    )
  }

  const completionPercent =
    project && project.totalTasks > 0
      ? Math.round((project.completedTasks / project.totalTasks) * 100)
      : 0

  const viewTabs: Array<{ id: ProjectViewMode; label: string; icon: typeof Kanban }> = [
    { id: 'board', label: 'Board', icon: Kanban },
    { id: 'list', label: 'List', icon: ListIcon },
    { id: 'overview', label: 'Overview', icon: LayoutGrid },
  ]

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      {/* Header & View Switcher */}
      <div className="flex flex-col gap-4 border-b pb-5 sm:flex-row sm:items-end sm:justify-between">
        <div className="space-y-1">
          <Button asChild variant="ghost" size="sm" className="-ml-2 mb-1">
            <Link to="/projects">
              <ArrowLeft className="h-4 w-4" />
              Back to Projects
            </Link>
          </Button>
          {project ? (
            <>
              <div className="flex flex-wrap items-center gap-2">
                <Badge variant="outline" className="font-mono">
                  {project.projectKey}
                </Badge>
                <h1 className="text-2xl font-semibold tracking-tight">{project.name}</h1>
                <ProjectStatusBadge status={project.status} />
                <PriorityBadge priority={project.priority} />
              </div>
              <p className="text-sm text-muted-foreground">
                {project.description || 'No project description.'} · Lead:{' '}
                {project.leadName || 'Unassigned'} · {project.completedTasks}/{project.totalTasks}{' '}
                done
              </p>
            </>
          ) : (
            <div className="space-y-2">
              <Skeleton className="h-7 w-64" />
              <Skeleton className="h-4 w-80" />
            </div>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div
            role="tablist"
            aria-label="Project view mode"
            className="inline-flex items-center rounded-lg border bg-muted/40 p-1"
          >
            {viewTabs.map((tab) => {
              const Icon = tab.icon
              const active = projectViewMode === tab.id
              return (
                <button
                  key={tab.id}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => setProjectViewMode(tab.id)}
                  className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
                    active
                      ? 'bg-background text-foreground shadow-sm'
                      : 'text-muted-foreground hover:text-foreground'
                  }`}
                >
                  <Icon className="h-3.5 w-3.5" />
                  {tab.label}
                </button>
              )
            })}
          </div>

          {canWriteTasks && (
            <Button
              onClick={() => {
                setQuickCreateStatus('TODO')
                setEditingTask(null)
                setTaskFormOpen(true)
              }}
            >
              <Plus className="h-4 w-4" />
              New Task
            </Button>
          )}
        </div>
      </div>

      {/* BOARD VIEW */}
      {projectViewMode === 'board' && (
        <KanbanBoardView
          projectId={projectId}
          canWrite={canWriteTasks}
          members={members}
          labels={labels}
          onOpenTask={openTaskDrawer}
          onQuickAddInColumn={(status) => {
            setQuickCreateStatus(status)
            setEditingTask(null)
            setTaskFormOpen(true)
          }}
        />
      )}

      {/* LIST VIEW */}
      {projectViewMode === 'list' && (
        <div className="space-y-5">
          <Card>
            <CardContent className="space-y-3 pt-6">
              <div className="grid gap-3 md:grid-cols-4">
                <div className="relative md:col-span-2">
                  <Search className="absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" />
                  <Input
                    value={search}
                    onChange={(e) => {
                      setSearch(e.target.value)
                      setPage(0)
                    }}
                    placeholder="Search by task key, title, or description..."
                    className="pl-9"
                  />
                </div>

                <Select
                  aria-label="Filter by status"
                  value={statusFilter}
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
                  aria-label="Filter by priority"
                  value={priorityFilter}
                  onChange={(e) => {
                    setPriorityFilter(e.target.value as TaskPriority | '')
                    setPage(0)
                  }}
                >
                  <option value="">All Priorities</option>
                  <option value="URGENT">URGENT</option>
                  <option value="HIGH">HIGH</option>
                  <option value="MEDIUM">MEDIUM</option>
                  <option value="LOW">LOW</option>
                </Select>
              </div>

              <div className="grid gap-3 sm:grid-cols-2 md:grid-cols-5">
                <Select
                  aria-label="Filter by assignee"
                  value={assigneeFilter}
                  onChange={(e) => {
                    setAssigneeFilter(e.target.value)
                    setPage(0)
                  }}
                >
                  <option value="">All Assignees</option>
                  <option value="UNASSIGNED">Unassigned Only</option>
                  {members.map((m) => (
                    <option key={m.userId} value={m.userId}>
                      {m.fullName}
                    </option>
                  ))}
                </Select>

                <Select
                  aria-label="Filter by label"
                  value={labelFilter}
                  onChange={(e) => {
                    setLabelFilter(e.target.value)
                    setPage(0)
                  }}
                >
                  <option value="">All Labels</option>
                  {labels.map((l) => (
                    <option key={l.id} value={l.id}>
                      {l.name}
                    </option>
                  ))}
                </Select>

                <Input
                  type="date"
                  aria-label="Due date from"
                  value={dueFrom}
                  onChange={(e) => {
                    setDueFrom(e.target.value)
                    setPage(0)
                  }}
                />

                <Input
                  type="date"
                  aria-label="Due date to"
                  value={dueTo}
                  onChange={(e) => {
                    setDueTo(e.target.value)
                    setPage(0)
                  }}
                />

                <div className="flex gap-2">
                  <Select
                    aria-label="Sort tasks by"
                    value={`${sortBy}:${sortDir}`}
                    onChange={(e) => {
                      const [sb, sd] = e.target.value.split(':')
                      setSortBy(sb)
                      setSortDir(sd as 'asc' | 'desc')
                      setPage(0)
                    }}
                  >
                    <option value="createdAt:desc">Newest</option>
                    <option value="updatedAt:desc">Recently Updated</option>
                    <option value="dueDate:asc">Due Date (Soonest)</option>
                    <option value="priority:desc">Highest Priority</option>
                    <option value="title:asc">Title (A–Z)</option>
                  </Select>
                  <Button variant="ghost" size="sm" onClick={resetFilters}>
                    Reset
                  </Button>
                </div>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between space-y-0">
              <div>
                <CardTitle>Tasks ({taskPage?.totalElements ?? 0})</CardTitle>
                <CardDescription>
                  Click any task title to open the detail drawer for inline edits and subtasks.
                </CardDescription>
              </div>
              <Select
                aria-label="Page size"
                value={String(size)}
                onChange={(e) => {
                  setSize(Number(e.target.value))
                  setPage(0)
                }}
                className="w-28"
              >
                <option value="10">10 / page</option>
                <option value="20">20 / page</option>
                <option value="50">50 / page</option>
              </Select>
            </CardHeader>
            <CardContent>
              {tasksQuery.isLoading ? (
                <div className="space-y-2 py-4">
                  <Skeleton className="h-10 w-full" />
                  <Skeleton className="h-10 w-full" />
                  <Skeleton className="h-10 w-full" />
                </div>
              ) : !taskPage || taskPage.items.length === 0 ? (
                <EmptyState
                  icon={Search}
                  title="No matching tasks found"
                  description="Clear active filters or create a new task in this project."
                  action={
                    canWriteTasks ? (
                      <Button
                        size="sm"
                        onClick={() => {
                          setQuickCreateStatus('TODO')
                          setEditingTask(null)
                          setTaskFormOpen(true)
                        }}
                      >
                        <Plus className="h-4 w-4" />
                        Create Task
                      </Button>
                    ) : undefined
                  }
                />
              ) : (
                <>
                  <div className="overflow-x-auto">
                    <table className="w-full text-left text-sm">
                      <thead>
                        <tr className="border-b text-xs uppercase text-muted-foreground">
                          <th className="py-2.5 pr-3">Key</th>
                          <th className="py-2.5 pr-3">Title</th>
                          <th className="py-2.5 pr-3">Status</th>
                          <th className="py-2.5 pr-3">Priority</th>
                          <th className="py-2.5 pr-3">Assignee</th>
                          <th className="py-2.5 pr-3">Due</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y">
                        {taskPage.items.map((t) => (
                          <tr key={t.id} className="hover:bg-muted/40">
                            <td className="py-3 pr-3 font-mono text-xs text-muted-foreground">
                              {t.taskKey}
                            </td>
                            <td className="py-3 pr-3">
                              <button
                                type="button"
                                onClick={() => openTaskDrawer(t.id)}
                                className="text-left font-medium hover:text-primary hover:underline"
                              >
                                {t.title}
                              </button>
                              <div className="mt-1 flex flex-wrap items-center gap-1.5">
                                {t.labels.map((lbl) => (
                                  <span
                                    key={lbl.id}
                                    className="inline-flex items-center gap-1 rounded-full border px-2 py-0 text-[10px]"
                                  >
                                    <span
                                      className="h-1.5 w-1.5 rounded-full"
                                      style={{ backgroundColor: lbl.color }}
                                    />
                                    {lbl.name}
                                  </span>
                                ))}
                                {t.subtaskCount > 0 && (
                                  <span className="text-[11px] text-muted-foreground">
                                    {t.completedSubtaskCount}/{t.subtaskCount} subtasks
                                  </span>
                                )}
                              </div>
                            </td>
                            <td className="py-3 pr-3">
                              {canWriteTasks ? (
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
                              ) : (
                                <TaskStatusBadge status={t.status} />
                              )}
                            </td>
                            <td className="py-3 pr-3">
                              {canWriteTasks ? (
                                <Select
                                  aria-label={`Priority for ${t.taskKey}`}
                                  value={t.priority}
                                  onChange={(e) =>
                                    quickPriorityMutation.mutate({
                                      task: t,
                                      priority: e.target.value as TaskPriority,
                                    })
                                  }
                                  className="h-8 w-28 text-xs"
                                >
                                  <option value="LOW">LOW</option>
                                  <option value="MEDIUM">MEDIUM</option>
                                  <option value="HIGH">HIGH</option>
                                  <option value="URGENT">URGENT</option>
                                </Select>
                              ) : (
                                <PriorityBadge priority={t.priority} />
                              )}
                            </td>
                            <td className="py-3 pr-3 text-xs">
                              {canWriteTasks ? (
                                <Select
                                  aria-label={`Assignee for ${t.taskKey}`}
                                  value={t.assigneeId || ''}
                                  onChange={(e) =>
                                    quickAssigneeMutation.mutate({
                                      taskId: t.id,
                                      assigneeId: e.target.value || null,
                                    })
                                  }
                                  className="h-8 w-36 text-xs"
                                >
                                  <option value="">Unassigned</option>
                                  {members.map((m) => (
                                    <option key={m.userId} value={m.userId}>
                                      {m.fullName}
                                    </option>
                                  ))}
                                </Select>
                              ) : t.assigneeName ? (
                                <div className="flex items-center gap-1.5">
                                  <UserAvatar name={t.assigneeName} size="sm" />
                                  <span>{t.assigneeName}</span>
                                </div>
                              ) : (
                                <span className="text-muted-foreground">Unassigned</span>
                              )}
                            </td>
                            <td className="py-3 pr-3 text-xs">
                              {t.dueDate ? (
                                <span className={t.overdue ? 'font-medium text-destructive' : ''}>
                                  {t.dueDate}
                                </span>
                              ) : (
                                <span className="text-muted-foreground">—</span>
                              )}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>

                  <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t pt-4 text-xs text-muted-foreground">
                    <span>
                      Page {taskPage.page + 1} of {Math.max(1, taskPage.totalPages)} (
                      {taskPage.totalElements} tasks)
                    </span>
                    <div className="flex items-center gap-2">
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
                </>
              )}
            </CardContent>
          </Card>
        </div>
      )}

      {/* OVERVIEW VIEW */}
      {projectViewMode === 'overview' && (
        <div className="space-y-6">
          <div className="grid gap-6 lg:grid-cols-3">
            <Card className="lg:col-span-2">
              <CardHeader>
                <CardTitle>Project Overview</CardTitle>
                <CardDescription>
                  Status breakdown, timeline, and delivery progress for {project?.name}.
                </CardDescription>
              </CardHeader>
              <CardContent className="space-y-5">
                <p className="text-sm text-muted-foreground">
                  {project?.description || 'No detailed description provided for this project.'}
                </p>

                <div className="grid gap-4 rounded-lg border bg-muted/20 p-4 sm:grid-cols-4">
                  <div>
                    <p className="text-xs text-muted-foreground">Completion</p>
                    <p className="mt-1 text-xl font-semibold">{completionPercent}%</p>
                  </div>
                  <div>
                    <p className="text-xs text-muted-foreground">Tasks Done</p>
                    <p className="mt-1 text-xl font-semibold">
                      {project?.completedTasks ?? 0} / {project?.totalTasks ?? 0}
                    </p>
                  </div>
                  <div>
                    <p className="text-xs text-muted-foreground">Start Date</p>
                    <p className="mt-1 text-sm font-medium">{project?.startDate || 'Not set'}</p>
                  </div>
                  <div>
                    <p className="text-xs text-muted-foreground">Target Date</p>
                    <p className="mt-1 text-sm font-medium">{project?.dueDate || 'Not set'}</p>
                  </div>
                </div>

                <div className="space-y-3">
                  <div className="flex items-center justify-between text-xs font-medium">
                    <span>Task Distribution by Status</span>
                    <span className="text-muted-foreground">
                      {overviewStats.sampleTotal} loaded tasks
                    </span>
                  </div>
                  <div className="space-y-2.5">
                    {STATUS_DISTRIBUTION_META.map((item) => {
                      const count = overviewStats.counts[item.status]
                      const pct =
                        overviewStats.sampleTotal > 0
                          ? Math.round((count / overviewStats.sampleTotal) * 100)
                          : 0
                      return (
                        <div key={item.status} className="space-y-1">
                          <div className="flex justify-between text-xs">
                            <span>{item.label}</span>
                            <span className="text-muted-foreground">
                              {count} ({pct}%)
                            </span>
                          </div>
                          <div className="h-2 overflow-hidden rounded-full bg-muted">
                            <div
                              className={`h-full rounded-full transition-all ${item.barClass}`}
                              style={{ width: `${pct}%` }}
                            />
                          </div>
                        </div>
                      )
                    })}
                  </div>
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2 text-base">
                  <CalendarClock className="h-4 w-4 text-primary" />
                  Upcoming Deadlines
                </CardTitle>
                <CardDescription>Open tasks ordered by due date</CardDescription>
              </CardHeader>
              <CardContent>
                {overviewTasksQuery.isLoading ? (
                  <div className="space-y-2">
                    <Skeleton className="h-10 w-full" />
                    <Skeleton className="h-10 w-full" />
                  </div>
                ) : overviewStats.upcoming.length === 0 ? (
                  <p className="text-xs text-muted-foreground">
                    No open tasks with scheduled due dates.
                  </p>
                ) : (
                  <div className="space-y-2">
                    {overviewStats.upcoming.map((t) => (
                      <button
                        key={t.id}
                        type="button"
                        onClick={() => openTaskDrawer(t.id)}
                        className="flex w-full items-center justify-between rounded-md border px-3 py-2 text-left text-xs transition-colors hover:bg-muted/50"
                      >
                        <div className="min-w-0 pr-2">
                          <span className="font-mono text-[11px] text-muted-foreground">
                            {t.taskKey}
                          </span>
                          <p className="truncate font-medium">{t.title}</p>
                        </div>
                        <span
                          className={`shrink-0 ${
                            t.overdue ? 'font-medium text-destructive' : 'text-muted-foreground'
                          }`}
                        >
                          {t.dueDate}
                        </span>
                      </button>
                    ))}
                  </div>
                )}
              </CardContent>
            </Card>
          </div>

          {/* Project Members & Workspace Labels Panels */}
          <div className="grid gap-6 md:grid-cols-2">
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2 text-base">
                  <Users className="h-4 w-4 text-primary" />
                  Project Members ({projectMembers.length})
                </CardTitle>
                <CardDescription>Workspace members assigned to this project.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-3">
                {projectMembers.length === 0 ? (
                  <p className="text-xs text-muted-foreground">No project members assigned.</p>
                ) : (
                  <div className="space-y-2">
                    {projectMembers.map((pm) => (
                      <div
                        key={pm.id}
                        className="flex items-center justify-between rounded-md border px-3 py-2 text-xs"
                      >
                        <div className="flex items-center gap-2.5">
                          <UserAvatar name={pm.fullName} size="sm" />
                          <div>
                            <p className="font-medium">{pm.fullName}</p>
                            <p className="text-muted-foreground">{pm.email}</p>
                          </div>
                        </div>
                        {canManageProject && (
                          <Button
                            size="icon"
                            variant="ghost"
                            className="h-7 w-7"
                            onClick={() => removeProjectMemberMutation.mutate(pm.userId)}
                            aria-label={`Remove ${pm.fullName} from project`}
                          >
                            <Trash2 className="h-3.5 w-3.5 text-destructive" />
                          </Button>
                        )}
                      </div>
                    ))}
                  </div>
                )}

                {canManageProject && (
                  <div className="flex gap-2 border-t pt-3">
                    <Select
                      aria-label="Select member to add"
                      value={selectedNewMemberId}
                      onChange={(e) => setSelectedNewMemberId(e.target.value)}
                    >
                      <option value="">Select workspace member...</option>
                      {members
                        .filter((m) => !projectMembers.some((pm) => pm.userId === m.userId))
                        .map((m) => (
                          <option key={m.userId} value={m.userId}>
                            {m.fullName}
                          </option>
                        ))}
                    </Select>
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={!selectedNewMemberId || addProjectMemberMutation.isPending}
                      onClick={() => addProjectMemberMutation.mutate(selectedNewMemberId)}
                    >
                      <UserPlus className="h-3.5 w-3.5" />
                      Add
                    </Button>
                  </div>
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2 text-base">
                  <Tag className="h-4 w-4 text-primary" />
                  Workspace Labels ({labels.length})
                </CardTitle>
                <CardDescription>
                  Shared labels available to tag tasks in this workspace.
                </CardDescription>
              </CardHeader>
              <CardContent className="space-y-3">
                {labels.length === 0 ? (
                  <p className="text-xs text-muted-foreground">No labels created yet.</p>
                ) : (
                  <div className="flex flex-wrap gap-2">
                    {labels.map((lbl) => (
                      <span
                        key={lbl.id}
                        className="inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs"
                      >
                        <span
                          className="h-2.5 w-2.5 rounded-full"
                          style={{ backgroundColor: lbl.color }}
                        />
                        {lbl.name}
                        {canWriteTasks && (
                          <button
                            type="button"
                            onClick={() => deleteLabelMutation.mutate(lbl.id)}
                            aria-label={`Delete label ${lbl.name}`}
                            className="ml-1 text-muted-foreground hover:text-destructive"
                          >
                            ×
                          </button>
                        )}
                      </span>
                    ))}
                  </div>
                )}

                {canWriteTasks && (
                  <form
                    onSubmit={(e) => {
                      e.preventDefault()
                      if (newLabelName.trim()) createLabelMutation.mutate()
                    }}
                    className="flex gap-2 border-t pt-3"
                  >
                    <Input
                      value={newLabelName}
                      onChange={(e) => setNewLabelName(e.target.value)}
                      placeholder="New label name"
                    />
                    <input
                      type="color"
                      aria-label="Label color"
                      value={newLabelColor}
                      onChange={(e) => setNewLabelColor(e.target.value)}
                      className="h-9 w-12 cursor-pointer rounded-md border bg-background p-1"
                    />
                    <Button
                      type="submit"
                      size="sm"
                      variant="outline"
                      disabled={!newLabelName.trim() || createLabelMutation.isPending}
                    >
                      <Plus className="h-3.5 w-3.5" />
                      Add
                    </Button>
                  </form>
                )}
              </CardContent>
            </Card>
          </div>

          <div className="grid gap-6 md:grid-cols-2">
            <ProjectMilestonesPanel projectId={projectId} canManage={canManageProject} />

            <Card>
              <CardHeader>
                <CardTitle className="text-base">Project Activity</CardTitle>
                <CardDescription>Recent task, milestone, and discussion updates.</CardDescription>
              </CardHeader>
              <CardContent>
                <ActivityTimeline scope="project" resourceId={projectId} />
              </CardContent>
            </Card>
          </div>
        </div>
      )}

      <TaskFormDialog
        open={taskFormOpen}
        onOpenChange={setTaskFormOpen}
        projectId={projectId}
        members={members}
        labels={labels}
        task={editingTask}
        defaultStatus={quickCreateStatus}
      />

      <TaskDetailDrawer
        taskId={selectedTaskId}
        onClose={closeTaskDrawer}
        canWrite={canWriteTasks}
      />
    </div>
  )
}
