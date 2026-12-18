import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  BarChart3,
  CheckCircle2,
  Clock,
  Download,
  Flag,
  FolderKanban,
  Info,
  ListChecks,
  Timer,
} from 'lucide-react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Line,
  LineChart,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { toast } from 'sonner'
import { listProjectsApi } from '@/lib/api/projects'
import { listMembersApi } from '@/lib/api/workspaces'
import {
  downloadTaskReportCsvApi,
  downloadWorkloadReportCsvApi,
  getAnalyticsOverviewApi,
} from '@/lib/api/collaboration'
import { extractApiErrorMessage } from '@/lib/api/client'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { EmptyState } from '@/components/shared/EmptyState'
import { PageHeader } from '@/components/shared/PageHeader'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import type { TaskPriority, TaskStatus } from '@/types/api'

type RangePreset = '7d' | '30d' | '90d' | 'custom'

const STATUS_COLORS: Record<TaskStatus, string> = {
  TODO: '#64748b',
  IN_PROGRESS: '#3b82f6',
  IN_REVIEW: '#8b5cf6',
  DONE: '#10b981',
}

const PRIORITY_COLORS: Record<TaskPriority, string> = {
  LOW: '#64748b',
  MEDIUM: '#3b82f6',
  HIGH: '#f59e0b',
  URGENT: '#ef4444',
}

function toYmd(d: Date): string {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function computePresetDates(preset: RangePreset): { from: string; to: string } {
  const today = new Date()
  const to = toYmd(today)
  const days = preset === '7d' ? 6 : preset === '90d' ? 89 : 29
  const fromDate = new Date(today.getFullYear(), today.getMonth(), today.getDate() - days)
  return { from: toYmd(fromDate), to }
}

function triggerCsvDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function AnalyticsPage() {
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)
  const [preset, setPreset] = useState<RangePreset>('30d')
  const initialRange = useMemo(() => computePresetDates('30d'), [])
  const [from, setFrom] = useState(initialRange.from)
  const [to, setTo] = useState(initialRange.to)
  const [projectId, setProjectId] = useState('')
  const [assigneeId, setAssigneeId] = useState('')
  const [statusFilter, setStatusFilter] = useState<TaskStatus | ''>('')
  const [priorityFilter, setPriorityFilter] = useState<TaskPriority | ''>('')
  const [includeArchived, setIncludeArchived] = useState(false)
  const [downloading, setDownloading] = useState<string | null>(null)

  const filterParams = {
    from,
    to,
    projectId: projectId || undefined,
    assigneeId: assigneeId || undefined,
    status: statusFilter,
    priority: priorityFilter,
    includeArchived,
  }

  const projectsQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, true],
    queryFn: () => listProjectsApi(activeWorkspaceId!, true),
    enabled: Boolean(activeWorkspaceId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'members'],
    queryFn: () => listMembersApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const analyticsQuery = useQuery({
    queryKey: ['analytics', activeWorkspaceId, filterParams],
    queryFn: () => getAnalyticsOverviewApi(activeWorkspaceId!, filterParams),
    enabled: Boolean(activeWorkspaceId),
  })

  const handlePresetChange = (next: RangePreset) => {
    setPreset(next)
    if (next !== 'custom') {
      const dates = computePresetDates(next)
      setFrom(dates.from)
      setTo(dates.to)
    }
  }

  const handleDownloadTaskCsv = async (
    reportType: 'FILTERED' | 'COMPLETION' | 'OVERDUE',
    filename: string,
  ) => {
    if (!activeWorkspaceId) return
    setDownloading(reportType)
    try {
      const blob = await downloadTaskReportCsvApi(activeWorkspaceId, {
        ...filterParams,
        reportType,
      })
      triggerCsvDownload(blob, filename)
      toast.success(`Downloaded ${filename}`)
    } catch (err) {
      toast.error(extractApiErrorMessage(err, 'Failed to download CSV report'))
    } finally {
      setDownloading(null)
    }
  }

  const handleDownloadWorkloadCsv = async () => {
    if (!activeWorkspaceId) return
    setDownloading('WORKLOAD')
    try {
      const blob = await downloadWorkloadReportCsvApi(activeWorkspaceId, filterParams)
      triggerCsvDownload(blob, 'teamflow-workload-report.csv')
      toast.success('Downloaded teamflow-workload-report.csv')
    } catch (err) {
      toast.error(extractApiErrorMessage(err, 'Failed to download workload CSV'))
    } finally {
      setDownloading(null)
    }
  }

  if (!activeWorkspaceId) {
    return (
      <EmptyState
        icon={BarChart3}
        title="No workspace selected"
        description="Select a workspace to inspect live metrics and export CSV reports."
        action={
          <Button asChild>
            <Link to="/workspaces">Go to Workspaces</Link>
          </Button>
        }
      />
    )
  }

  const data = analyticsQuery.data

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <PageHeader
        title="Analytics & Reports"
        description="Real-time PostgreSQL workspace aggregations, historical trends, and formula-safe CSV exports."
        actions={
          <div className="flex flex-wrap gap-2">
            <Button
              size="sm"
              variant="outline"
              disabled={Boolean(downloading)}
              onClick={() => void handleDownloadTaskCsv('FILTERED', 'teamflow-tasks-report.csv')}
            >
              <Download className="h-3.5 w-3.5" />
              Tasks CSV
            </Button>
            <Button
              size="sm"
              variant="outline"
              disabled={Boolean(downloading)}
              onClick={() => void handleDownloadTaskCsv('OVERDUE', 'teamflow-overdue-report.csv')}
            >
              <Download className="h-3.5 w-3.5" />
              Overdue CSV
            </Button>
            <Button
              size="sm"
              variant="outline"
              disabled={Boolean(downloading)}
              onClick={() =>
                void handleDownloadTaskCsv('COMPLETION', 'teamflow-completion-report.csv')
              }
            >
              <Download className="h-3.5 w-3.5" />
              Completion CSV
            </Button>
            <Button
              size="sm"
              variant="outline"
              disabled={Boolean(downloading)}
              onClick={() => void handleDownloadWorkloadCsv()}
            >
              <Download className="h-3.5 w-3.5" />
              Workload CSV
            </Button>
          </div>
        }
      />

      {/* Filter Bar */}
      <Card>
        <CardContent className="space-y-3 pt-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div
              role="tablist"
              aria-label="Analytics date range presets"
              className="inline-flex rounded-lg border bg-muted/40 p-1"
            >
              {(
                [
                  { id: '7d', label: 'Last 7d' },
                  { id: '30d', label: 'Last 30d' },
                  { id: '90d', label: 'Last 90d' },
                  { id: 'custom', label: 'Custom' },
                ] as const
              ).map((p) => (
                <button
                  key={p.id}
                  type="button"
                  role="tab"
                  aria-selected={preset === p.id}
                  onClick={() => handlePresetChange(p.id)}
                  className={`rounded-md px-3 py-1 text-xs font-medium ${
                    preset === p.id
                      ? 'bg-background text-foreground shadow-sm'
                      : 'text-muted-foreground hover:text-foreground'
                  }`}
                >
                  {p.label}
                </button>
              ))}
            </div>

            <div className="flex flex-wrap items-center gap-2 text-xs">
              <Input
                type="date"
                aria-label="Analytics from date"
                value={from}
                onChange={(e) => {
                  setPreset('custom')
                  setFrom(e.target.value)
                }}
                className="h-8 w-36"
              />
              <span className="text-muted-foreground">to</span>
              <Input
                type="date"
                aria-label="Analytics to date"
                value={to}
                onChange={(e) => {
                  setPreset('custom')
                  setTo(e.target.value)
                }}
                className="h-8 w-36"
              />
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
            <Select
              aria-label="Filter analytics by project"
              value={projectId}
              onChange={(e) => setProjectId(e.target.value)}
              className="h-9 text-xs"
            >
              <option value="">All Projects</option>
              {(projectsQuery.data || []).map((p) => (
                <option key={p.id} value={p.id}>
                  {p.projectKey} · {p.name}
                </option>
              ))}
            </Select>

            <Select
              aria-label="Filter analytics by team member"
              value={assigneeId}
              onChange={(e) => setAssigneeId(e.target.value)}
              className="h-9 text-xs"
            >
              <option value="">All Members</option>
              {(membersQuery.data || []).map((m) => (
                <option key={m.userId} value={m.userId}>
                  {m.fullName}
                </option>
              ))}
            </Select>

            <Select
              aria-label="Filter analytics by status"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as TaskStatus | '')}
              className="h-9 text-xs"
            >
              <option value="">All Statuses</option>
              <option value="TODO">To Do</option>
              <option value="IN_PROGRESS">In Progress</option>
              <option value="IN_REVIEW">In Review</option>
              <option value="DONE">Done</option>
            </Select>

            <Select
              aria-label="Filter analytics by priority"
              value={priorityFilter}
              onChange={(e) => setPriorityFilter(e.target.value as TaskPriority | '')}
              className="h-9 text-xs"
            >
              <option value="">All Priorities</option>
              <option value="LOW">LOW</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="HIGH">HIGH</option>
              <option value="URGENT">URGENT</option>
            </Select>

            <label className="flex cursor-pointer items-center gap-2 rounded-md border px-3 text-xs">
              <input
                type="checkbox"
                checked={includeArchived}
                onChange={(e) => setIncludeArchived(e.target.checked)}
                className="h-3.5 w-3.5 accent-primary"
              />
              Include archived projects
            </label>
          </div>
        </CardContent>
      </Card>

      {analyticsQuery.isLoading ? (
        <div className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-6">
            {Array.from({ length: 6 }).map((_, i) => (
              <Skeleton key={i} className="h-24 w-full rounded-xl" />
            ))}
          </div>
          <div className="grid gap-6 lg:grid-cols-2">
            <Skeleton className="h-72 w-full rounded-xl" />
            <Skeleton className="h-72 w-full rounded-xl" />
          </div>
        </div>
      ) : data ? (
        <>
          {/* KPI Summary Row */}
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-6">
            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <ListChecks className="h-3.5 w-3.5 text-primary" />
                  Total Tasks
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">{data.tasks.totalTasks}</p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600" />
                  Completion Rate
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">{data.tasks.completionRatePercent}%</p>
                <p className="text-[11px] text-muted-foreground">
                  {data.tasks.completedTasks} done
                </p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <Clock className="h-3.5 w-3.5 text-blue-500" />
                  In Progress
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">{data.tasks.inProgressTasks}</p>
                <p className="text-[11px] text-muted-foreground">
                  {data.tasks.pendingTasks} total pending
                </p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <Clock className="h-3.5 w-3.5 text-destructive" />
                  Overdue
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p
                  className={`text-2xl font-semibold ${
                    data.tasks.overdueTasks > 0 ? 'text-destructive' : ''
                  }`}
                >
                  {data.tasks.overdueTasks}
                </p>
                <p className="text-[11px] text-muted-foreground">
                  {data.tasks.unassignedTasks} unassigned
                </p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <Timer className="h-3.5 w-3.5 text-primary" />
                  Avg Cycle Time
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">
                  {data.trends.averageCompletionHours !== null
                    ? `${data.trends.averageCompletionHours}h`
                    : '—'}
                </p>
                <p className="text-[11px] text-muted-foreground">
                  {data.trends.completedWithDurationCount} samples
                </p>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-2">
                <CardDescription className="flex items-center gap-1.5 text-xs">
                  <FolderKanban className="h-3.5 w-3.5 text-primary" />
                  Projects
                </CardDescription>
              </CardHeader>
              <CardContent>
                <p className="text-2xl font-semibold">{data.projects.activeProjects}</p>
                <p className="text-[11px] text-muted-foreground">
                  {data.projects.completedProjects} done · {data.projects.overdueProjects} overdue
                </p>
              </CardContent>
            </Card>
          </div>

          {/* Charts Grid */}
          <div className="grid gap-6 lg:grid-cols-2">
            <Card>
              <CardHeader>
                <CardTitle className="text-base">Task Status Distribution</CardTitle>
                <CardDescription>Open and completed counts across Kanban columns.</CardDescription>
              </CardHeader>
              <CardContent className="h-72">
                {data.tasks.totalTasks === 0 ? (
                  <EmptyState
                    icon={BarChart3}
                    title="No tasks in selection"
                    description="Adjust date or project filters to inspect status distribution."
                  />
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie
                        data={data.tasks.statusDistribution}
                        dataKey="count"
                        nameKey="status"
                        cx="50%"
                        cy="50%"
                        innerRadius={58}
                        outerRadius={90}
                        isAnimationActive={false}
                      >
                        {data.tasks.statusDistribution.map((entry) => (
                          <Cell key={entry.status} fill={STATUS_COLORS[entry.status]} />
                        ))}
                      </Pie>
                      <Tooltip />
                      <Legend />
                    </PieChart>
                  </ResponsiveContainer>
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="text-base">Priority Distribution</CardTitle>
                <CardDescription>Task volume grouped by priority tier.</CardDescription>
              </CardHeader>
              <CardContent className="h-72">
                {data.tasks.totalTasks === 0 ? (
                  <EmptyState
                    icon={BarChart3}
                    title="No tasks in selection"
                    description="Adjust filters to view priority counts."
                  />
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={data.tasks.priorityDistribution}>
                      <CartesianGrid strokeDasharray="3 3" opacity={0.25} />
                      <XAxis dataKey="priority" tick={{ fontSize: 12 }} />
                      <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
                      <Tooltip />
                      <Bar
                        dataKey="count"
                        name="Tasks"
                        radius={[6, 6, 0, 0]}
                        isAnimationActive={false}
                      >
                        {data.tasks.priorityDistribution.map((entry) => (
                          <Cell key={entry.priority} fill={PRIORITY_COLORS[entry.priority]} />
                        ))}
                      </Bar>
                    </BarChart>
                  </ResponsiveContainer>
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="text-base">Creation & Completion Trends</CardTitle>
                <CardDescription>
                  Daily timestamps recorded from {data.from} to {data.to} (no synthetic backfill).
                </CardDescription>
              </CardHeader>
              <CardContent className="h-72">
                <ResponsiveContainer width="100%" height="100%">
                  <LineChart data={data.trends.dailyTrends}>
                    <CartesianGrid strokeDasharray="3 3" opacity={0.25} />
                    <XAxis
                      dataKey="date"
                      tick={{ fontSize: 11 }}
                      tickFormatter={(v: string) => v.slice(5)}
                    />
                    <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
                    <Tooltip />
                    <Legend />
                    <Line
                      type="monotone"
                      dataKey="createdCount"
                      name="Created"
                      stroke="#3b82f6"
                      strokeWidth={2}
                      dot={false}
                      isAnimationActive={false}
                    />
                    <Line
                      type="monotone"
                      dataKey="completedCount"
                      name="Completed"
                      stroke="#10b981"
                      strokeWidth={2}
                      dot={false}
                      isAnimationActive={false}
                    />
                  </LineChart>
                </ResponsiveContainer>
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="text-base">Team Workload Distribution</CardTitle>
                <CardDescription>
                  Assigned vs completed vs overdue counts ({data.workload.unassignedTasks}{' '}
                  unassigned). Counts reflect task allocation only, not employee productivity.
                </CardDescription>
              </CardHeader>
              <CardContent className="h-72">
                {data.workload.members.length === 0 ? (
                  <EmptyState
                    icon={BarChart3}
                    title="No member workload data"
                    description="Assign tasks to workspace members to view workload distribution."
                  />
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart layout="vertical" data={data.workload.members} margin={{ left: 16 }}>
                      <CartesianGrid strokeDasharray="3 3" opacity={0.25} />
                      <XAxis type="number" allowDecimals={false} tick={{ fontSize: 12 }} />
                      <YAxis
                        type="category"
                        dataKey="fullName"
                        width={110}
                        tick={{ fontSize: 11 }}
                      />
                      <Tooltip />
                      <Legend />
                      <Bar
                        dataKey="pendingTasks"
                        name="Pending"
                        stackId="a"
                        fill="#3b82f6"
                        isAnimationActive={false}
                      />
                      <Bar
                        dataKey="completedTasks"
                        name="Completed"
                        stackId="a"
                        fill="#10b981"
                        isAnimationActive={false}
                      />
                    </BarChart>
                  </ResponsiveContainer>
                )}
              </CardContent>
            </Card>
          </div>

          {/* Project Completion & Milestones */}
          <div className="grid gap-6 lg:grid-cols-2">
            <Card>
              <CardHeader>
                <CardTitle className="text-base">Project Completion Progress</CardTitle>
                <CardDescription>
                  Task completion percentage and overdue counts per project.
                </CardDescription>
              </CardHeader>
              <CardContent className="space-y-3">
                {data.projects.projects.length === 0 ? (
                  <p className="text-xs text-muted-foreground">No matching projects found.</p>
                ) : (
                  data.projects.projects.map((p) => (
                    <Link
                      key={p.projectId}
                      to={`/projects/${p.projectId}`}
                      className="block rounded-lg border p-3 transition-colors hover:bg-muted/40"
                    >
                      <div className="flex items-center justify-between text-xs">
                        <span className="font-medium">
                          <Badge variant="outline" className="mr-2 font-mono text-[10px]">
                            {p.projectKey}
                          </Badge>
                          {p.projectName}
                        </span>
                        <span className="text-muted-foreground">
                          {p.completedTasks}/{p.totalTasks} ({p.completionRatePercent}%)
                          {p.overdueTasks > 0 && (
                            <span className="ml-2 font-medium text-destructive">
                              {p.overdueTasks} overdue
                            </span>
                          )}
                        </span>
                      </div>
                      <div className="mt-2 h-2 overflow-hidden rounded-full bg-muted">
                        <div
                          className="h-full rounded-full bg-primary"
                          style={{ width: `${p.completionRatePercent}%` }}
                        />
                      </div>
                    </Link>
                  ))
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2 text-base">
                  <Flag className="h-4 w-4 text-primary" />
                  Upcoming Project Milestones
                </CardTitle>
                <CardDescription>Scheduled targets approaching soon.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-2">
                {data.projects.upcomingMilestones.length === 0 ? (
                  <p className="text-xs text-muted-foreground">
                    No upcoming incomplete milestones.
                  </p>
                ) : (
                  data.projects.upcomingMilestones.map((m) => (
                    <Link
                      key={m.id}
                      to={`/projects/${m.projectId}`}
                      className="flex items-center justify-between rounded-md border px-3 py-2 text-xs hover:bg-muted/40"
                    >
                      <span className="flex items-center gap-2 font-medium">
                        <Badge variant="outline" className="font-mono text-[10px]">
                          {m.projectKey}
                        </Badge>
                        {m.title}
                      </span>
                      <span className="text-muted-foreground">{m.targetDate}</span>
                    </Link>
                  ))
                )}
              </CardContent>
            </Card>
          </div>

          {/* Metric Definitions Transparency Card */}
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2 text-sm">
                <Info className="h-4 w-4 text-primary" />
                Metric Definitions & Calculation Boundaries
              </CardTitle>
            </CardHeader>
            <CardContent className="grid gap-2 text-xs text-muted-foreground sm:grid-cols-2">
              {Object.entries(data.metricDefinitions).map(([k, desc]) => (
                <div key={k} className="rounded border bg-muted/20 p-2.5">
                  <span className="font-mono font-medium text-foreground">{k}: </span>
                  <span>{desc}</span>
                </div>
              ))}
            </CardContent>
          </Card>
        </>
      ) : null}
    </div>
  )
}
