import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from '@/features/auth/authStore'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { ProjectDetailPage } from '@/features/projects/ProjectDetailPage'
import { TaskDetailDrawer } from '@/features/tasks/TaskDetailDrawer'
import { WorkspacesPage } from '@/features/workspaces/WorkspacesPage'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { useRealtimeNotifications } from '@/hooks/useRealtimeNotifications'
import { useUiStore } from '@/stores/uiStore'
import * as collabApi from '@/lib/api/collaboration'
import * as projectsApi from '@/lib/api/projects'
import * as tasksApi from '@/lib/api/tasks'
import * as workspacesApi from '@/lib/api/workspaces'

const stompCallbacks: {
  onConnect?: () => void
  onWebSocketClose?: () => void
  onStompError?: () => void
  messageHandler?: (frame: { body: string }) => void
} = {}

vi.mock('@stomp/stompjs', () => ({
  Client: class MockStompClient {
    onConnect?: () => void
    onWebSocketClose?: () => void
    onStompError?: () => void
    constructor(config: {
      onConnect?: () => void
      onWebSocketClose?: () => void
      onStompError?: () => void
    }) {
      stompCallbacks.onConnect = config.onConnect
      stompCallbacks.onWebSocketClose = config.onWebSocketClose
      stompCallbacks.onStompError = config.onStompError
    }
    activate() {
      stompCallbacks.onConnect?.()
    }
    deactivate() {
      return Promise.resolve()
    }
    subscribe(_dest: string, handler: (frame: { body: string }) => void) {
      stompCallbacks.messageHandler = handler
      return { unsubscribe: vi.fn() }
    }
  },
}))

vi.mock('@/lib/api/workspaces', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/workspaces')>()
  return {
    ...actual,
    getWorkspaceApi: vi.fn(),
    listWorkspacesApi: vi.fn(),
    createWorkspaceApi: vi.fn(),
    listMembersApi: vi.fn(),
    listMyInvitationsApi: vi.fn(),
    acceptInvitationByIdApi: vi.fn(),
    declineInvitationByIdApi: vi.fn(),
    addProjectMemberApi: vi.fn(),
    removeProjectMemberApi: vi.fn(),
  }
})

vi.mock('@/lib/api/projects', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/projects')>()
  return {
    ...actual,
    getProjectApi: vi.fn(),
    listProjectMembersApi: vi.fn(),
    listProjectsApi: vi.fn(),
    addProjectMemberApi: vi.fn(),
    removeProjectMemberApi: vi.fn(),
  }
})

vi.mock('@/lib/api/tasks', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/tasks')>()
  return {
    ...actual,
    getTaskApi: vi.fn(),
    updateTaskApi: vi.fn(),
    updateTaskStatusApi: vi.fn(),
    updateTaskAssigneeApi: vi.fn(),
    deleteTaskApi: vi.fn(),
    attachLabelApi: vi.fn(),
    detachLabelApi: vi.fn(),
    listSubtasksApi: vi.fn(),
    createSubtaskApi: vi.fn(),
    updateSubtaskApi: vi.fn(),
    reorderSubtasksApi: vi.fn(),
    deleteSubtaskApi: vi.fn(),
    listWorkspaceLabelsApi: vi.fn(),
    createLabelApi: vi.fn(),
    deleteLabelApi: vi.fn(),
    listProjectTasksApi: vi.fn(),
    addProjectMemberApi: vi.fn(),
    removeProjectMemberApi: vi.fn(),
  }
})

vi.mock('@/lib/api/collaboration', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/collaboration')>()
  return {
    ...actual,
    listWatchersApi: vi.fn(),
    followTaskApi: vi.fn(),
    unfollowTaskApi: vi.fn(),
    listCommentsApi: vi.fn(),
    listTaskActivityApi: vi.fn(),
    listProjectActivityApi: vi.fn(),
    listProjectMilestonesApi: vi.fn(),
    getUnreadNotificationCountApi: vi.fn(),
    listNotificationsApi: vi.fn(),
    markNotificationReadApi: vi.fn(),
    markAllNotificationsReadApi: vi.fn(),
  }
})

function RealtimeProbe({ qc }: { qc: QueryClient }) {
  const state = useRealtimeNotifications()
  const count = qc.getQueryData<number>(['notifications', 'unread-count']) ?? 0
  return (
    <div>
      <span data-testid="rt-state">{state}</span>
      <span data-testid="rt-count">{count}</span>
    </div>
  )
}

describe('Phase 7 Detail Drawer, Project Views, Workspaces Dialog & Realtime Hook Coverage', () => {
  const now = new Date().toISOString()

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
    totalTasks: 2,
    completedTasks: 1,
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
    title: 'Optimize DB pool',
    description: 'Tune HikariCP settings',
    status: 'IN_PROGRESS' as const,
    priority: 'HIGH' as const,
    creatorId: 'u-1',
    creatorName: 'Alex Rivera',
    assigneeId: 'u-1',
    assigneeName: 'Alex Rivera',
    assigneeEmail: 'alex@teamflow.local',
    dueDate: '2026-12-28',
    overdue: false,
    estimatedMinutes: 60,
    position: 0,
    completedAt: null,
    labels: [{ id: 'l-1', workspaceId: 'ws-1', name: 'Backend', color: '#2563EB', createdAt: now }],
    subtaskCount: 2,
    completedSubtaskCount: 1,
    version: 1,
    createdAt: now,
    updatedAt: now,
  }

  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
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
    useUiStore.setState({ projectViewMode: 'overview' })
  })

  it('connects realtime STOMP notifications, deduplicates frames, and handles close/error fallback', async () => {
    const qc = new QueryClient()
    qc.setQueryData(['notifications', 'unread-count'], 2)

    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <RealtimeProbe qc={qc} />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(screen.getByTestId('rt-state')).toHaveTextContent('connected')

    act(() => {
      stompCallbacks.messageHandler?.({
        body: JSON.stringify({
          id: 'notif-1',
          type: 'USER_MENTIONED',
          title: 'Mentioned on CORE-1',
          message: 'Ping',
          actionUrl: '/projects/p-1?task=t-1',
          read: false,
          createdAt: now,
        }),
      })
      // Duplicate frame must be deduplicated
      stompCallbacks.messageHandler?.({
        body: JSON.stringify({ id: 'notif-1', title: 'Duplicate' }),
      })
    })

    expect(qc.getQueryData(['notifications', 'unread-count'])).toBe(3)

    act(() => {
      stompCallbacks.onWebSocketClose?.()
    })
    expect(screen.getByTestId('rt-state')).toHaveTextContent('polling-fallback')

    act(() => {
      stompCallbacks.onStompError?.()
    })
    expect(screen.getByTestId('rt-state')).toHaveTextContent('polling-fallback')
  })

  it('updates fields, labels, subtasks, and deletes inside TaskDetailDrawer', async () => {
    vi.mocked(tasksApi.getTaskApi).mockResolvedValue(task)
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
    vi.mocked(tasksApi.listWorkspaceLabelsApi).mockResolvedValue([
      { id: 'l-1', workspaceId: 'ws-1', name: 'Backend', color: '#2563EB', createdAt: now },
      { id: 'l-2', workspaceId: 'ws-1', name: 'UrgentFix', color: '#EF4444', createdAt: now },
    ])
    vi.mocked(tasksApi.listSubtasksApi).mockResolvedValue([
      {
        id: 's-1',
        taskId: 't-1',
        title: 'Step 1',
        completed: false,
        position: 0,
        createdAt: now,
        updatedAt: now,
      },
      {
        id: 's-2',
        taskId: 't-1',
        title: 'Step 2',
        completed: true,
        position: 1,
        createdAt: now,
        updatedAt: now,
      },
    ])
    vi.mocked(collabApi.listWatchersApi).mockResolvedValue([])
    vi.mocked(collabApi.listCommentsApi).mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })
    vi.mocked(collabApi.listTaskActivityApi).mockResolvedValue({
      items: [],
      page: 0,
      size: 30,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })
    vi.mocked(tasksApi.updateTaskApi).mockResolvedValue(task)
    vi.mocked(tasksApi.updateTaskStatusApi).mockResolvedValue({ ...task, status: 'DONE' })
    vi.mocked(tasksApi.updateTaskAssigneeApi).mockResolvedValue(task)
    vi.mocked(tasksApi.attachLabelApi).mockResolvedValue(task)
    vi.mocked(tasksApi.detachLabelApi).mockResolvedValue(task)
    vi.mocked(tasksApi.createSubtaskApi).mockResolvedValue({
      id: 's-3',
      taskId: 't-1',
      title: 'Verify metrics',
      completed: false,
      position: 2,
      createdAt: now,
      updatedAt: now,
    })
    vi.mocked(tasksApi.updateSubtaskApi).mockResolvedValue({
      id: 's-1',
      taskId: 't-1',
      title: 'Step 1',
      completed: true,
      position: 0,
      createdAt: now,
      updatedAt: now,
    })
    vi.mocked(tasksApi.reorderSubtasksApi).mockResolvedValue([
      {
        id: 's-2',
        taskId: 't-1',
        title: 'Step 2',
        completed: true,
        position: 0,
        createdAt: now,
        updatedAt: now,
      },
      {
        id: 's-1',
        taskId: 't-1',
        title: 'Step 1',
        completed: false,
        position: 1,
        createdAt: now,
        updatedAt: now,
      },
    ])
    vi.mocked(tasksApi.deleteSubtaskApi).mockResolvedValue(undefined)
    vi.mocked(tasksApi.deleteTaskApi).mockResolvedValue(undefined)

    const onClose = vi.fn()
    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <TaskDetailDrawer taskId="t-1" onClose={onClose} canWrite={true} />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Optimize DB pool')).toBeInTheDocument()
    expect(await screen.findByText('Step 1')).toBeInTheDocument()

    // Edit description
    fireEvent.click(screen.getByText('Tune HikariCP settings'))
    fireEvent.click(await screen.findByRole('button', { name: /Save Description/i }))
    await waitFor(() => expect(tasksApi.updateTaskApi).toHaveBeenCalled())

    // Status & Priority & Label toggle
    fireEvent.change(screen.getByLabelText(/^Status$/i), { target: { value: 'DONE' } })
    await waitFor(() => expect(tasksApi.updateTaskStatusApi).toHaveBeenCalledWith('t-1', 'DONE'))

    fireEvent.change(screen.getByLabelText(/^Priority$/i), { target: { value: 'URGENT' } })
    fireEvent.click(screen.getByRole('button', { name: /UrgentFix/i }))
    await waitFor(() => expect(tasksApi.attachLabelApi).toHaveBeenCalledWith('t-1', 'l-2'))

    // Add subtask & move subtask & delete subtask
    fireEvent.change(screen.getByPlaceholderText(/Add a subtask/i), {
      target: { value: 'Verify metrics' },
    })
    fireEvent.click(screen.getByRole('button', { name: /^Add$/i }))
    await waitFor(() =>
      expect(tasksApi.createSubtaskApi).toHaveBeenCalledWith('t-1', 'Verify metrics'),
    )

    fireEvent.click(screen.getAllByRole('button', { name: /Move subtask down/i })[0])
    await waitFor(() => expect(tasksApi.reorderSubtasksApi).toHaveBeenCalled())

    fireEvent.click(screen.getAllByRole('button', { name: /Delete subtask/i })[0])
    await waitFor(() => expect(tasksApi.deleteSubtaskApi).toHaveBeenCalled())

    // Switch to Activity tab
    fireEvent.click(screen.getByRole('tab', { name: /Activity/i }))
    await waitFor(() => expect(collabApi.listTaskActivityApi).toHaveBeenCalled())
  })

  it('switches Board/List/Overview in ProjectDetailPage and creates Workspace in WorkspacesPage', async () => {
    vi.mocked(workspacesApi.getWorkspaceApi).mockResolvedValue(workspace)
    vi.mocked(workspacesApi.listWorkspacesApi).mockResolvedValue([
      workspace,
      {
        ...workspace,
        id: 'ws-2',
        name: 'Design Studio',
        slug: 'design-studio',
        currentUserRole: 'MEMBER',
      },
    ])
    vi.mocked(workspacesApi.listMembersApi).mockResolvedValue([
      {
        id: 'm-1',
        userId: 'u-1',
        fullName: 'Alex Rivera',
        email: 'alex@teamflow.local',
        avatarUrl: null,
        role: 'OWNER',
        joinedAt: now,
      },
    ])
    vi.mocked(workspacesApi.listMyInvitationsApi).mockResolvedValue([
      {
        id: 'inv-1',
        workspaceId: 'ws-2',
        workspaceName: 'Growth Ops',
        email: 'alex@teamflow.local',
        role: 'MEMBER',
        status: 'PENDING',
        invitedByName: 'Sam',
        invitedByEmail: 'sam@teamflow.local',
        expiresAt: now,
        createdAt: now,
      },
    ])
    vi.mocked(workspacesApi.createWorkspaceApi).mockResolvedValue({
      ...workspace,
      id: 'ws-new',
      name: 'New Venture',
    })
    vi.mocked(workspacesApi.declineInvitationByIdApi).mockResolvedValue(undefined)

    vi.mocked(projectsApi.getProjectApi).mockResolvedValue(project)
    vi.mocked(projectsApi.listProjectMembersApi).mockResolvedValue([])
    vi.mocked(projectsApi.addProjectMemberApi).mockResolvedValue({
      id: 'pm-1',
      userId: 'u-1',
      fullName: 'Alex Rivera',
      email: 'alex@teamflow.local',
      avatarUrl: null,
      assignedAt: now,
    })
    vi.mocked(tasksApi.listWorkspaceLabelsApi).mockResolvedValue([
      { id: 'l-1', workspaceId: 'ws-1', name: 'Backend', color: '#2563EB', createdAt: now },
    ])
    vi.mocked(tasksApi.createLabelApi).mockResolvedValue({
      id: 'l-2',
      workspaceId: 'ws-1',
      name: 'Security',
      color: '#EF4444',
      createdAt: now,
    })
    vi.mocked(tasksApi.deleteLabelApi).mockResolvedValue(undefined)
    vi.mocked(tasksApi.listProjectTasksApi).mockResolvedValue({
      items: [task],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    vi.mocked(collabApi.listProjectMilestonesApi).mockResolvedValue([])
    vi.mocked(collabApi.listProjectActivityApi).mockResolvedValue({
      items: [],
      page: 0,
      size: 25,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })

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

    expect(await screen.findByText('Core Platform')).toBeInTheDocument()
    expect(await screen.findByText('Project Overview')).toBeInTheDocument()
    expect(screen.getByText('50%')).toBeInTheDocument()

    // Add project member & create/delete workspace label in Overview
    fireEvent.change(await screen.findByLabelText(/Select member to add/i), {
      target: { value: 'u-1' },
    })
    const addButtons = screen.getAllByRole('button', { name: /^Add$/i })
    fireEvent.click(addButtons[0])
    await waitFor(() =>
      expect(projectsApi.addProjectMemberApi).toHaveBeenCalledWith('ws-1', 'p-1', 'u-1'),
    )

    const labelInput = screen.getByPlaceholderText(/New label name/i)
    fireEvent.change(labelInput, {
      target: { value: 'Security' },
    })
    fireEvent.submit(labelInput.closest('form')!)
    await waitFor(() => expect(tasksApi.createLabelApi).toHaveBeenCalled())
    fireEvent.click(screen.getByRole('button', { name: /Delete label Backend/i }))
    await waitFor(() => expect(tasksApi.deleteLabelApi).toHaveBeenCalledWith('ws-1', 'l-1'))

    // Switch to Board tab
    fireEvent.click(screen.getByRole('tab', { name: /Board/i }))
    expect(await screen.findByText('Optimize DB pool')).toBeInTheDocument()

    // WorkspacesPage CreateWorkspaceDialog + invitation decline
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <WorkspacesPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(await screen.findByText('Growth Ops')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Decline/i }))
    await waitFor(() =>
      expect(workspacesApi.declineInvitationByIdApi).toHaveBeenCalledWith(
        'inv-1',
        expect.anything(),
      ),
    )

    fireEvent.click(screen.getByRole('button', { name: /Switch Workspace/i }))
    expect(useWorkspaceStore.getState().activeWorkspaceId).toBe('ws-2')

    fireEvent.click(screen.getByRole('button', { name: /New Workspace/i }))
    fireEvent.change(await screen.findByLabelText(/Workspace Name/i), {
      target: { value: 'New Venture' },
    })
    fireEvent.click(screen.getByRole('button', { name: /^Create Workspace$/i }))
    await waitFor(() => expect(workspacesApi.createWorkspaceApi).toHaveBeenCalled())
  })

  it('opens NotificationBell item, marks unread notification read, and navigates', async () => {
    const sampleNotification = {
      id: 'n-1',
      recipientId: 'u-1',
      actorId: 'u-2',
      actorName: 'Priya Nair',
      actorAvatarUrl: null,
      workspaceId: 'ws-1',
      workspaceName: 'Acme',
      type: 'TASK_ASSIGNED' as const,
      title: 'Assigned TF-42',
      message: 'Priya assigned TF-42 to you',
      resourceType: 'TASK',
      resourceId: 't-1',
      actionUrl: '/tasks/t-1',
      read: false,
      createdAt: now,
      readAt: null,
    }
    vi.mocked(collabApi.getUnreadNotificationCountApi).mockResolvedValue(1)
    vi.mocked(collabApi.listNotificationsApi).mockResolvedValue({
      items: [sampleNotification],
      page: 0,
      size: 8,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    vi.mocked(collabApi.markNotificationReadApi).mockResolvedValue({
      ...sampleNotification,
      read: true,
      readAt: now,
    })

    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <NotificationBell connectionState="connected" />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    fireEvent.click(await screen.findByRole('button', { name: /Notifications \(1 unread\)/i }))
    fireEvent.click(await screen.findByText('Assigned TF-42'))
    await waitFor(() =>
      expect(collabApi.markNotificationReadApi).toHaveBeenCalledWith('n-1', expect.anything()),
    )
  })
})
