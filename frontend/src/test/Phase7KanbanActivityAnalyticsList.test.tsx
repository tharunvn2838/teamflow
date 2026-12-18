import { DndContext } from '@dnd-kit/core'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ActivityPage } from '@/features/activity/ActivityPage'
import { AnalyticsPage } from '@/features/analytics/AnalyticsPage'
import { useAuthStore } from '@/features/auth/authStore'
import { CalendarPage } from '@/features/calendar/CalendarPage'
import { CommentThreadPanel } from '@/features/comments/CommentThreadPanel'
import { KanbanBoardPage } from '@/features/kanban/KanbanBoardPage'
import { KanbanTaskCard } from '@/features/kanban/KanbanTaskCard'
import { ProjectDetailPage } from '@/features/projects/ProjectDetailPage'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { useUiStore } from '@/stores/uiStore'
import * as collabApi from '@/lib/api/collaboration'
import * as projectsApi from '@/lib/api/projects'
import * as tasksApi from '@/lib/api/tasks'
import * as workspacesApi from '@/lib/api/workspaces'

vi.mock('@/lib/api/workspaces', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/workspaces')>()
  return {
    ...actual,
    getWorkspaceApi: vi.fn(),
    listMembersApi: vi.fn(),
  }
})

vi.mock('@/lib/api/projects', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/projects')>()
  return {
    ...actual,
    listProjectsApi: vi.fn(),
    getProjectApi: vi.fn(),
    listProjectMembersApi: vi.fn(),
  }
})

vi.mock('@/lib/api/tasks', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/tasks')>()
  return {
    ...actual,
    listWorkspaceLabelsApi: vi.fn(),
    listProjectTasksApi: vi.fn(),
    updateTaskStatusApi: vi.fn(),
    updateTaskApi: vi.fn(),
    updateTaskAssigneeApi: vi.fn(),
  }
})

vi.mock('@/lib/api/collaboration', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/collaboration')>()
  return {
    ...actual,
    listCommentsApi: vi.fn(),
    createCommentApi: vi.fn(),
    updateCommentApi: vi.fn(),
    deleteCommentApi: vi.fn(),
    getWorkspaceCalendarApi: vi.fn(),
    updateTaskDueDateApi: vi.fn(),
    getAnalyticsOverviewApi: vi.fn(),
    listProjectMilestonesApi: vi.fn(),
    listProjectActivityApi: vi.fn(),
    listWorkspaceActivityApi: vi.fn(),
    downloadWorkloadReportCsvApi: vi.fn(),
  }
})

describe('Phase 7 Project List Filters, Comments Replies, Kanban Page, Calendar & Analytics Views', () => {
  const now = new Date().toISOString()
  const today = new Date().toISOString().slice(0, 10)

  const workspace = {
    id: 'ws-1',
    name: 'Acme Engineering',
    slug: 'acme-eng',
    description: 'Core workspace',
    ownerId: 'u-1',
    ownerName: 'Alex Rivera',
    currentUserRole: 'OWNER' as const,
    defaultMemberRole: 'MEMBER' as const,
    allowMemberInvites: false,
    memberCount: 1,
    version: 0,
    createdAt: now,
    updatedAt: now,
  }

  const project = {
    id: 'p-1',
    workspaceId: 'ws-1',
    projectKey: 'CORE',
    name: 'Core Platform',
    description: 'Backend APIs',
    status: 'ACTIVE' as const,
    priority: 'HIGH' as const,
    leadId: 'u-1',
    leadName: 'Alex Rivera',
    startDate: '2026-12-01',
    dueDate: '2026-12-31',
    archivedAt: null,
    createdById: 'u-1',
    createdByName: 'Alex Rivera',
    totalTasks: 1,
    completedTasks: 0,
    version: 0,
    createdAt: now,
    updatedAt: now,
  }

  const task = {
    id: 't-1',
    workspaceId: 'ws-1',
    projectId: 'p-1',
    projectKey: 'CORE',
    projectName: 'Core Platform',
    taskKey: 'CORE-1',
    title: 'Benchmark login pool',
    description: 'Measure Hikari usage',
    status: 'TODO' as const,
    priority: 'HIGH' as const,
    creatorId: 'u-1',
    creatorName: 'Alex Rivera',
    assigneeId: 'u-1',
    assigneeName: 'Alex Rivera',
    assigneeEmail: 'alex@teamflow.local',
    dueDate: today,
    overdue: false,
    estimatedMinutes: 45,
    position: 0,
    completedAt: null,
    labels: [{ id: 'l-1', workspaceId: 'ws-1', name: 'Backend', color: '#2563EB', createdAt: now }],
    subtaskCount: 1,
    completedSubtaskCount: 0,
    version: 0,
    createdAt: now,
    updatedAt: now,
  }

  beforeEach(() => {
    vi.clearAllMocks()
    useAuthStore.setState({
      accessToken: 'tok-1',
      isInitialized: true,
      user: {
        id: 'u-1',
        email: 'alex@teamflow.local',
        fullName: 'Alex Rivera',
        emailVerified: true,
        active: true,
        timezone: 'UTC',
        createdAt: now,
        updatedAt: now,
      },
    })
    useWorkspaceStore.setState({ activeWorkspaceId: 'ws-1' })
    useUiStore.setState({ projectViewMode: 'list' })

    vi.mocked(workspacesApi.getWorkspaceApi).mockResolvedValue(workspace)
    vi.mocked(workspacesApi.listMembersApi).mockResolvedValue([
      {
        id: 'm-1',
        userId: 'u-1',
        fullName: 'Alex Rivera',
        email: 'alex@teamflow.local',
        role: 'OWNER',
        avatarUrl: null,
        joinedAt: now,
      },
    ])
    vi.mocked(projectsApi.listProjectsApi).mockResolvedValue([project])
    vi.mocked(projectsApi.getProjectApi).mockResolvedValue(project)
    vi.mocked(projectsApi.listProjectMembersApi).mockResolvedValue([])
    vi.mocked(tasksApi.listWorkspaceLabelsApi).mockResolvedValue([
      { id: 'l-1', workspaceId: 'ws-1', name: 'Backend', color: '#2563EB', createdAt: now },
    ])
    vi.mocked(tasksApi.listProjectTasksApi).mockResolvedValue({
      items: [task],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    vi.mocked(tasksApi.updateTaskStatusApi).mockResolvedValue({ ...task, status: 'IN_PROGRESS' })
    vi.mocked(tasksApi.updateTaskApi).mockResolvedValue({ ...task, priority: 'URGENT' })
    vi.mocked(tasksApi.updateTaskAssigneeApi).mockResolvedValue({ ...task, assigneeId: null })
  })

  it('filters, sorts, inline-updates status/priority/assignee, and resets filters in ProjectDetailPage List View', async () => {
    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/projects/p-1']}>
          <Routes>
            <Route path="/projects/:projectId" element={<ProjectDetailPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Benchmark login pool')).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText(/Filter by priority/i), { target: { value: 'HIGH' } })
    fireEvent.change(screen.getByLabelText(/Filter by assignee/i), { target: { value: 'u-1' } })
    fireEvent.change(screen.getByLabelText(/Filter by label/i), { target: { value: 'l-1' } })
    fireEvent.change(screen.getByLabelText(/Sort tasks by/i), { target: { value: 'title:asc' } })

    const statusSelect = await screen.findByLabelText(/Status for CORE-1/i)
    fireEvent.change(statusSelect, {
      target: { value: 'IN_PROGRESS' },
    })
    await waitFor(() =>
      expect(tasksApi.updateTaskStatusApi).toHaveBeenCalledWith('t-1', 'IN_PROGRESS'),
    )

    fireEvent.change(screen.getByLabelText(/Priority for CORE-1/i), { target: { value: 'URGENT' } })
    await waitFor(() => expect(tasksApi.updateTaskApi).toHaveBeenCalled())

    fireEvent.change(screen.getByLabelText(/Assignee for CORE-1/i), { target: { value: '' } })
    await waitFor(() => expect(tasksApi.updateTaskAssigneeApi).toHaveBeenCalledWith('t-1', null))

    fireEvent.click(screen.getByRole('button', { name: /^Reset$/i }))
  })

  it('handles @mention autocomplete, reply, edit, and delete in CommentThreadPanel', async () => {
    const comment = {
      id: 'c-1',
      taskId: 't-1',
      workspaceId: 'ws-1',
      parentCommentId: null,
      authorId: 'u-1',
      authorName: 'Alex Rivera',
      authorAvatarUrl: null,
      body: 'Initial note',
      edited: false,
      editedAt: null,
      version: 0,
      createdAt: now,
      updatedAt: now,
      mentions: [],
      replies: [],
    }
    vi.mocked(collabApi.listCommentsApi).mockResolvedValue({
      items: [comment],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    vi.mocked(collabApi.createCommentApi).mockResolvedValue(comment)
    vi.mocked(collabApi.updateCommentApi).mockResolvedValue({ ...comment, edited: true })
    vi.mocked(collabApi.deleteCommentApi).mockResolvedValue(undefined)

    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <CommentThreadPanel
            taskId="t-1"
            canWrite={true}
            userRole="OWNER"
            members={[
              {
                id: 'm-1',
                userId: 'u-1',
                fullName: 'Alex Rivera',
                email: 'alex@teamflow.local',
                role: 'OWNER',
                avatarUrl: null,
                joinedAt: now,
              },
            ]}
          />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Initial note')).toBeInTheDocument()

    // Trigger @mention autocomplete
    const input = screen.getByLabelText(/New comment/i)
    fireEvent.change(input, { target: { value: 'Ping @Al', selectionStart: 8 } })
    expect(
      await screen.findByRole('listbox', { name: /Mention workspace member/i }),
    ).toBeInTheDocument()
    fireEvent.keyDown(input, { key: 'ArrowDown' })
    fireEvent.keyDown(input, { key: 'Enter' })

    // Edit comment
    fireEvent.click(screen.getByRole('button', { name: /Edit comment/i }))
    fireEvent.change(screen.getByLabelText(/Edit comment body/i), {
      target: { value: 'Updated note' },
    })
    fireEvent.click(screen.getByRole('button', { name: /^Save$/i }))
    await waitFor(() =>
      expect(collabApi.updateCommentApi).toHaveBeenCalledWith('c-1', { body: 'Updated note' }),
    )

    // Reply to comment
    fireEvent.click(screen.getByRole('button', { name: /^Reply$/i }))
    fireEvent.change(screen.getByLabelText(/Write a reply/i), { target: { value: 'Reply note' } })
    const replyBtns = screen.getAllByRole('button', { name: /^Reply$/i })
    fireEvent.click(replyBtns[replyBtns.length - 1])
    await waitFor(() => expect(collabApi.createCommentApi).toHaveBeenCalled())

    // Delete comment
    fireEvent.click(screen.getByRole('button', { name: /^Delete comment$/i }))
    fireEvent.click(await screen.findByRole('button', { name: /^Delete Comment$/i }))
    await waitFor(() => expect(collabApi.deleteCommentApi).toHaveBeenCalledWith('c-1'))
  })

  it('switches CalendarPage views (Week/Agenda/Today) and AnalyticsPage filters (7d/90d/Project/Priority) & KanbanBoardPage', async () => {
    vi.mocked(collabApi.getWorkspaceCalendarApi).mockResolvedValue({
      from: today,
      to: today,
      tasks: [task],
      milestones: [
        {
          id: 'ms-1',
          projectId: 'p-1',
          projectKey: 'CORE',
          projectName: 'Core Platform',
          workspaceId: 'ws-1',
          title: 'v1.0 Freeze',
          description: null,
          targetDate: today,
          completed: false,
          completedAt: null,
          createdById: 'u-1',
          createdByName: 'Alex Rivera',
          version: 0,
          createdAt: now,
          updatedAt: now,
        },
      ],
    })
    vi.mocked(collabApi.updateTaskDueDateApi).mockResolvedValue(task)
    vi.mocked(collabApi.getAnalyticsOverviewApi).mockResolvedValue({
      from: today,
      to: today,
      tasks: {
        totalTasks: 5,
        completedTasks: 3,
        pendingTasks: 2,
        inProgressTasks: 1,
        overdueTasks: 1,
        unassignedTasks: 0,
        completionRatePercent: 60,
        statusDistribution: [
          { status: 'TODO', count: 1 },
          { status: 'IN_PROGRESS', count: 1 },
          { status: 'IN_REVIEW', count: 0 },
          { status: 'DONE', count: 3 },
        ],
        priorityDistribution: [
          { priority: 'LOW', count: 0 },
          { priority: 'MEDIUM', count: 0 },
          { priority: 'HIGH', count: 5 },
          { priority: 'URGENT', count: 0 },
        ],
      },
      projects: {
        activeProjects: 1,
        completedProjects: 0,
        overdueProjects: 0,
        projects: [
          {
            projectId: 'p-1',
            projectKey: 'CORE',
            projectName: 'Core Platform',
            status: 'ACTIVE',
            dueDate: '2026-12-31',
            totalTasks: 5,
            completedTasks: 3,
            overdueTasks: 1,
            completionRatePercent: 60,
          },
        ],
        upcomingMilestones: [],
      },
      workload: {
        unassignedTasks: 0,
        members: [
          {
            userId: 'u-1',
            fullName: 'Alex Rivera',
            avatarUrl: null,
            assignedTasks: 5,
            completedTasks: 3,
            pendingTasks: 2,
            overdueTasks: 1,
          },
        ],
      },
      trends: {
        from: today,
        to: today,
        averageCompletionHours: 4.5,
        completedWithDurationCount: 3,
        dailyTrends: [{ date: today, createdCount: 2, completedCount: 1, overdueSnapshotCount: 0 }],
      },
      metricDefinitions: { completionRatePercent: 'Done / Total' },
    })

    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    })

    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <KanbanBoardPage />
          <CalendarPage />
          <AnalyticsPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Benchmark login pool')).toBeInTheDocument()

    // Calendar Week & Agenda switches + navigation
    fireEvent.click(screen.getByRole('tab', { name: /^Week$/i }))
    fireEvent.click(screen.getByRole('tab', { name: /^Agenda$/i }))
    expect(await screen.findByText(/v1\.0 Freeze/i)).toBeInTheDocument()

    // Analytics presets & filters
    fireEvent.click(screen.getByRole('tab', { name: /Last 7d/i }))
    fireEvent.click(screen.getByRole('tab', { name: /Last 90d/i }))
    fireEvent.change(screen.getByLabelText(/Filter analytics by project/i), {
      target: { value: 'p-1' },
    })
    fireEvent.change(screen.getByLabelText(/Filter analytics by priority/i), {
      target: { value: 'HIGH' },
    })

    // Workload CSV + custom dates + ActivityPage + KanbanTaskCard menu actions
    vi.mocked(collabApi.downloadWorkloadReportCsvApi).mockResolvedValue(new Blob(['user\nAlex\n']))
    fireEvent.change(screen.getByLabelText(/Analytics from date/i), {
      target: { value: '2026-11-01' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Workload CSV/i }))
    await waitFor(() => expect(collabApi.downloadWorkloadReportCsvApi).toHaveBeenCalled())

    vi.mocked(collabApi.listWorkspaceActivityApi).mockResolvedValue({
      items: [
        {
          id: 'act-1',
          workspaceId: 'ws-1',
          projectId: 'p-1',
          taskId: 't-1',
          actorId: 'u-1',
          actorName: 'Alex Rivera',
          actorAvatarUrl: null,
          actionType: 'TASK_CREATED',
          resourceType: 'TASK',
          resourceId: 't-1',
          description: 'Alex Rivera created CORE-1',
          metadataJson: null,
          createdAt: now,
        },
      ],
      page: 0,
      size: 25,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })

    cleanup()
    const onOpen = vi.fn()
    const onMoveToStatus = vi.fn()
    const onDelete = vi.fn()
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <ActivityPage />
          <DndContext>
            <KanbanTaskCard
              task={task}
              canWrite={true}
              onOpen={onOpen}
              onMoveToStatus={onMoveToStatus}
              onDelete={onDelete}
            />
          </DndContext>
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText(/Workspace Activity/i)).toBeInTheDocument()
    expect(await screen.findByText(/Alex Rivera created CORE-1/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Actions for CORE-1/i }))
    fireEvent.click(await screen.findByRole('button', { name: /^In Progress$/i }))
    expect(onMoveToStatus).toHaveBeenCalledWith(task, 'IN_PROGRESS')

    fireEvent.click(screen.getByRole('button', { name: /Actions for CORE-1/i }))
    fireEvent.click(await screen.findByRole('button', { name: /^Delete Task$/i }))
    expect(onDelete).toHaveBeenCalledWith(task)
  })
})
