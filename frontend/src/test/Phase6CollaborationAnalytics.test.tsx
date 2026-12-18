import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { CommentThreadPanel } from '@/features/comments/CommentThreadPanel'
import { NotificationsPage } from '@/features/notifications/NotificationsPage'
import { CalendarPage } from '@/features/calendar/CalendarPage'
import { AnalyticsPage } from '@/features/analytics/AnalyticsPage'
import { ActivityTimeline } from '@/features/activity/ActivityTimeline'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import * as collabApi from '@/lib/api/collaboration'
import * as workspaceApi from '@/lib/api/workspaces'
import * as projectApi from '@/lib/api/projects'
import type { PageResponse, WorkspaceMember } from '@/types/api'

class ResizeObserverMock {
  observe() {}
  unobserve() {}
  disconnect() {}
}

if (typeof window !== 'undefined' && !window.ResizeObserver) {
  window.ResizeObserver = ResizeObserverMock
}

if (typeof URL !== 'undefined' && !URL.createObjectURL) {
  URL.createObjectURL = vi.fn(() => 'blob:mock-csv')
  URL.revokeObjectURL = vi.fn()
}

function renderWithQuery(ui: React.ReactElement) {
  const client = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>,
  )
}

const U1 = '00000000-0000-0000-0000-000000000001'
const U2 = '00000000-0000-0000-0000-000000000002'

const MEMBERS: WorkspaceMember[] = [
  {
    id: 'm-1',
    userId: U1,
    email: 'alice@teamflow.dev',
    fullName: 'Alice Mercer',
    avatarUrl: null,
    role: 'OWNER',
    joinedAt: '2026-12-14T00:00:00Z',
  },
  {
    id: 'm-2',
    userId: U2,
    email: 'bob@teamflow.dev',
    fullName: 'Bob Vance',
    avatarUrl: null,
    role: 'MEMBER',
    joinedAt: '2026-12-14T00:00:00Z',
  },
]

const emptyPage = <T,>(items: T[]): PageResponse<T> => ({
  items,
  page: 0,
  size: 20,
  totalElements: items.length,
  totalPages: 1,
  first: true,
  last: true,
})

describe('Phase 6 Comments, Mentions, Notifications, Calendar, Activity & Analytics', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    useAuthStore.setState({
      accessToken: 'jwt',
      isInitialized: true,
      user: {
        id: U1,
        email: 'alice@teamflow.dev',
        fullName: 'Alice Mercer',
        emailVerified: true,
        active: true,
        timezone: 'UTC',
        createdAt: '2026-12-14T00:00:00Z',
        updatedAt: '2026-12-14T00:00:00Z',
      },
    })
    useWorkspaceStore.setState({ activeWorkspaceId: 'ws-1' })
  })

  it('renders threaded comments with SafeMarkdown and supports @mention autocomplete', async () => {
    vi.spyOn(collabApi, 'listCommentsApi').mockResolvedValue(
      emptyPage([
        {
          id: 'c-1',
          taskId: 't-1',
          workspaceId: 'ws-1',
          parentCommentId: null,
          authorId: U2,
          authorName: 'Bob Vance',
          authorAvatarUrl: null,
          body: `Look at [bad](javascript:alert(1)) and @[Old Bob](${U2})`,
          edited: true,
          editedAt: '2026-12-15T10:00:00Z',
          version: 1,
          createdAt: '2026-12-15T09:00:00Z',
          updatedAt: '2026-12-15T10:00:00Z',
          mentions: [{ userId: U2, fullName: 'Bob Updated', email: 'bob@teamflow.dev' }],
          replies: [
            {
              id: 'c-2',
              taskId: 't-1',
              workspaceId: 'ws-1',
              parentCommentId: 'c-1',
              authorId: U1,
              authorName: 'Alice Mercer',
              authorAvatarUrl: null,
              body: 'Acknowledged!',
              edited: false,
              editedAt: null,
              version: 0,
              createdAt: '2026-12-15T09:30:00Z',
              updatedAt: '2026-12-15T09:30:00Z',
              mentions: [],
              replies: [],
            },
          ],
        },
      ]),
    )
    const createSpy = vi.spyOn(collabApi, 'createCommentApi').mockResolvedValue({
      id: 'c-3',
      taskId: 't-1',
      workspaceId: 'ws-1',
      parentCommentId: null,
      authorId: U1,
      authorName: 'Alice Mercer',
      authorAvatarUrl: null,
      body: `Ping @[Bob Vance](${U2}) `,
      edited: false,
      editedAt: null,
      version: 0,
      createdAt: '2026-12-15T11:00:00Z',
      updatedAt: '2026-12-15T11:00:00Z',
      mentions: [],
      replies: [],
    })

    renderWithQuery(
      <CommentThreadPanel taskId="t-1" members={MEMBERS} canWrite={true} userRole="OWNER" />,
    )

    expect(await screen.findByText('edited')).toBeInTheDocument()
    expect(screen.getByText('@Bob Updated')).toBeInTheDocument()
    expect(screen.getByText('Acknowledged!')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'bad' })).not.toBeInTheDocument()

    const box = screen.getByLabelText('New comment') as HTMLTextAreaElement
    fireEvent.change(box, { target: { value: 'Ping @Bob', selectionStart: 9 } })

    const option = await screen.findByRole('option', { name: /Bob Vance/i })
    expect(option).toBeInTheDocument()
    fireEvent.mouseDown(option)

    expect(box.value).toContain(`@[Bob Vance](${U2})`)
    fireEvent.click(screen.getByRole('button', { name: /^Comment$/i }))

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith('t-1', {
        body: expect.stringContaining(`@[Bob Vance](${U2})`),
      })
    })
  })

  it('filters NotificationsPage and marks notifications read', async () => {
    const listSpy = vi.spyOn(collabApi, 'listNotificationsApi').mockResolvedValue(
      emptyPage([
        {
          id: 'n-1',
          recipientId: 'u-1',
          actorId: 'u-2',
          actorName: 'Bob Vance',
          actorAvatarUrl: null,
          workspaceId: 'ws-1',
          workspaceName: 'Eng Core',
          type: 'USER_MENTIONED',
          title: 'Bob mentioned you on CORE-1',
          message: 'Please review',
          resourceType: 'TASK',
          resourceId: 't-1',
          actionUrl: '/projects/p-1?task=t-1',
          read: false,
          readAt: null,
          createdAt: '2026-12-16T10:00:00Z',
        },
      ]),
    )
    const markAllSpy = vi.spyOn(collabApi, 'markAllNotificationsReadApi').mockResolvedValue(1)

    renderWithQuery(<NotificationsPage />)

    expect(await screen.findByText('Bob mentioned you on CORE-1')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('tab', { name: 'Unread Only' }))
    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ unreadOnly: true }))
    })

    fireEvent.click(screen.getByRole('button', { name: /Mark all read/i }))
    await waitFor(() => {
      expect(markAllSpy).toHaveBeenCalled()
    })
  })

  it('renders CalendarPage month/week/agenda views with tasks and milestones', async () => {
    vi.spyOn(workspaceApi, 'getWorkspaceApi').mockResolvedValue({
      id: 'ws-1',
      name: 'Eng',
      slug: 'eng',
      description: null,
      ownerId: 'u-1',
      ownerName: 'Alice Mercer',
      currentUserRole: 'OWNER',
      defaultMemberRole: 'MEMBER',
      allowMemberInvites: false,
      memberCount: 2,
      version: 0,
      createdAt: '2026-12-14T00:00:00Z',
      updatedAt: '2026-12-14T00:00:00Z',
    })
    vi.spyOn(projectApi, 'listProjectsApi').mockResolvedValue([])
    vi.spyOn(workspaceApi, 'listMembersApi').mockResolvedValue(MEMBERS)

    const todayYmd = new Intl.DateTimeFormat('en-CA', { timeZone: 'UTC' }).format(new Date())
    vi.spyOn(collabApi, 'getWorkspaceCalendarApi').mockResolvedValue({
      from: todayYmd,
      to: todayYmd,
      tasks: [
        {
          id: 't-1',
          workspaceId: 'ws-1',
          projectId: 'p-1',
          projectName: 'Core',
          projectKey: 'CORE',
          taskKey: 'CORE-9',
          title: 'Launch Milestone QA',
          description: null,
          status: 'IN_PROGRESS',
          priority: 'HIGH',
          creatorId: 'u-1',
          creatorName: 'Alice Mercer',
          assigneeId: 'u-1',
          assigneeName: 'Alice Mercer',
          assigneeEmail: 'alice@teamflow.dev',
          dueDate: todayYmd,
          overdue: false,
          estimatedMinutes: 60,
          position: 1000,
          completedAt: null,
          labels: [],
          subtaskCount: 0,
          completedSubtaskCount: 0,
          version: 0,
          createdAt: '2026-12-14T00:00:00Z',
          updatedAt: '2026-12-14T00:00:00Z',
        },
      ],
      milestones: [
        {
          id: 'ms-1',
          workspaceId: 'ws-1',
          projectId: 'p-1',
          projectKey: 'CORE',
          projectName: 'Core',
          title: 'Phase 6 Beta Cutoff',
          description: null,
          targetDate: todayYmd,
          completed: false,
          completedAt: null,
          createdById: 'u-1',
          createdByName: 'Alice Mercer',
          version: 0,
          createdAt: '2026-12-14T00:00:00Z',
          updatedAt: '2026-12-14T00:00:00Z',
        },
      ],
    })

    renderWithQuery(<CalendarPage />)

    expect(await screen.findByText('Phase 6 Beta Cutoff')).toBeInTheDocument()
    expect(screen.getByText(/Launch Milestone QA/)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('tab', { name: 'Agenda' }))
    expect(await screen.findByText('Project Milestones')).toBeInTheDocument()
  })

  it('renders AnalyticsPage KPIs, charts, metric definitions, and exports CSV reports', async () => {
    vi.spyOn(projectApi, 'listProjectsApi').mockResolvedValue([])
    vi.spyOn(workspaceApi, 'listMembersApi').mockResolvedValue(MEMBERS)
    vi.spyOn(collabApi, 'getAnalyticsOverviewApi').mockResolvedValue({
      from: '2026-11-17',
      to: '2026-12-16',
      tasks: {
        totalTasks: 4,
        completedTasks: 2,
        pendingTasks: 2,
        inProgressTasks: 1,
        overdueTasks: 1,
        unassignedTasks: 1,
        completionRatePercent: 50,
        statusDistribution: [
          { status: 'TODO', count: 1 },
          { status: 'IN_PROGRESS', count: 1 },
          { status: 'IN_REVIEW', count: 0 },
          { status: 'DONE', count: 2 },
        ],
        priorityDistribution: [
          { priority: 'LOW', count: 1 },
          { priority: 'MEDIUM', count: 1 },
          { priority: 'HIGH', count: 1 },
          { priority: 'URGENT', count: 1 },
        ],
      },
      projects: {
        activeProjects: 1,
        completedProjects: 0,
        overdueProjects: 0,
        projects: [],
        upcomingMilestones: [],
      },
      workload: {
        unassignedTasks: 1,
        members: [
          {
            userId: 'u-1',
            fullName: 'Alice Mercer',
            avatarUrl: null,
            assignedTasks: 3,
            completedTasks: 2,
            pendingTasks: 1,
            overdueTasks: 0,
          },
        ],
      },
      trends: {
        from: '2026-11-17',
        to: '2026-12-16',
        averageCompletionHours: 6.5,
        completedWithDurationCount: 2,
        dailyTrends: [
          { date: '2026-12-16', createdCount: 2, completedCount: 1, overdueSnapshotCount: 0 },
        ],
      },
      metricDefinitions: {
        completionRatePercent: 'completedTasks / totalTasks * 100',
      },
    })
    const csvSpy = vi
      .spyOn(collabApi, 'downloadTaskReportCsvApi')
      .mockResolvedValue(new Blob(['Task Key\nCORE-1\n'], { type: 'text/csv' }))

    renderWithQuery(<AnalyticsPage />)

    expect(await screen.findByText('50%')).toBeInTheDocument()
    expect(screen.getByText('6.5h')).toBeInTheDocument()
    expect(screen.getByText(/Metric Definitions/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Tasks CSV/i }))
    await waitFor(() => {
      expect(csvSpy).toHaveBeenCalled()
    })
  })

  it('filters ActivityTimeline by event type', async () => {
    const actSpy = vi.spyOn(collabApi, 'listWorkspaceActivityApi').mockResolvedValue(
      emptyPage([
        {
          id: 'ev-1',
          workspaceId: 'ws-1',
          projectId: 'p-1',
          taskId: 't-1',
          actorId: 'u-1',
          actorName: 'Alice Mercer',
          actorAvatarUrl: null,
          actionType: 'TASK_STATUS_CHANGED',
          resourceType: 'TASK',
          resourceId: 't-1',
          description: 'Alice Mercer moved CORE-1 from To Do to Done',
          metadataJson: null,
          createdAt: '2026-12-16T10:00:00Z',
        },
      ]),
    )

    renderWithQuery(<ActivityTimeline scope="workspace" resourceId="ws-1" />)

    expect(
      await screen.findByText('Alice Mercer moved CORE-1 from To Do to Done'),
    ).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Filter activity by event type'), {
      target: { value: 'TASK_STATUS_CHANGED' },
    })
    await waitFor(() => {
      expect(actSpy).toHaveBeenLastCalledWith(
        'ws-1',
        expect.objectContaining({ actionType: 'TASK_STATUS_CHANGED' }),
      )
    })
  })
})
