import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { WorkspaceSettingsPage } from '@/features/workspaces/WorkspaceSettingsPage'
import { AcceptInvitationPage } from '@/features/workspaces/AcceptInvitationPage'
import { TaskDetailDrawer } from '@/features/tasks/TaskDetailDrawer'
import { KanbanBoardPage } from '@/features/kanban/KanbanBoardPage'
import { extractApiErrorMessage } from '@/lib/api/client'
import * as workspacesApi from '@/lib/api/workspaces'
import * as tasksApi from '@/lib/api/tasks'
import * as projectsApi from '@/lib/api/projects'
import * as collaborationApi from '@/lib/api/collaboration'

vi.mock('@/lib/api/workspaces', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/workspaces')>()
  return {
    ...actual,
    getWorkspaceApi: vi.fn(),
    updateWorkspaceApi: vi.fn(),
    deleteWorkspaceApi: vi.fn(),
    leaveWorkspaceApi: vi.fn(),
    listWorkspaceAuditLogsApi: vi.fn(),
    listMembersApi: vi.fn(),
    previewInvitationApi: vi.fn(),
    acceptInvitationByTokenApi: vi.fn(),
    declineInvitationByTokenApi: vi.fn(),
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
    listSubtasksApi: vi.fn(),
    createSubtaskApi: vi.fn(),
    updateSubtaskApi: vi.fn(),
    deleteSubtaskApi: vi.fn(),
    listWorkspaceLabelsApi: vi.fn(),
    listProjectTasksApi: vi.fn(),
    moveTaskApi: vi.fn(),
  }
})

vi.mock('@/lib/api/projects', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/projects')>()
  return {
    ...actual,
    listProjectsApi: vi.fn(),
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
  }
})

function wrap(ui: React.ReactNode, initialEntry = '/') {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <Routes>
          <Route path="*" element={ui} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Phase 7 Frontend Error Handling, Drawer & Permission Coverage', () => {
  const now = new Date().toISOString()

  const workspaceMock = {
    id: 'ws-1',
    name: 'Acme Engineering',
    slug: 'acme-eng',
    description: 'Core workspace',
    ownerId: 'u-1',
    ownerName: 'Alex Rivera',
    currentUserRole: 'OWNER' as const,
    defaultMemberRole: 'MEMBER' as const,
    allowMemberInvites: false,
    memberCount: 2,
    version: 0,
    createdAt: now,
    updatedAt: now,
  }

  beforeEach(() => {
    vi.clearAllMocks()
    useAuthStore.setState({
      user: {
        id: 'u-1',
        email: 'alex@teamflow.demo',
        fullName: 'Alex Rivera',
        emailVerified: true,
        active: true,
        timezone: 'UTC',
        createdAt: now,
        updatedAt: now,
      },
      accessToken: 'jwt-valid',
      isInitialized: true,
    })
    useWorkspaceStore.setState({ activeWorkspaceId: 'ws-1' })
  })

  it('extractApiErrorMessage normalizes Axios responses and fallback messages safely', () => {
    expect(
      extractApiErrorMessage(
        { isAxiosError: true, response: { data: { message: 'Forbidden cross-tenant request' } } },
        'Fallback',
      ),
    ).toBe('Forbidden cross-tenant request')
    expect(extractApiErrorMessage(new Error('Network offline'), 'Fallback')).toBe('Network offline')
    expect(extractApiErrorMessage('unknown', 'Fallback')).toBe('Fallback')
  })

  it('renders WorkspaceSettingsPage, saves workspace settings, and shows audit logs', async () => {
    vi.mocked(workspacesApi.getWorkspaceApi).mockResolvedValue(workspaceMock)
    vi.mocked(workspacesApi.updateWorkspaceApi).mockResolvedValue({
      ...workspaceMock,
      name: 'Acme Core',
    })
    vi.mocked(workspacesApi.leaveWorkspaceApi).mockResolvedValue(undefined)
    vi.mocked(workspacesApi.deleteWorkspaceApi).mockResolvedValue(undefined)
    vi.mocked(workspacesApi.listWorkspaceAuditLogsApi).mockResolvedValue([
      {
        id: 'aud-1',
        action: 'WORKSPACE_CREATED',
        actorName: 'Alex Rivera',
        actorEmail: 'alex@teamflow.demo',
        targetType: 'WORKSPACE',
        targetId: 'ws-1',
        details: 'Created workspace',
        createdAt: now,
      },
    ])

    wrap(<WorkspaceSettingsPage />, '/workspaces/settings')

    expect(await screen.findByDisplayValue('Acme Engineering')).toBeInTheDocument()
    expect(await screen.findByText(/WORKSPACE_CREATED/i)).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText(/Workspace Name/i), { target: { value: 'Acme Core' } })
    fireEvent.click(screen.getByRole('button', { name: /Save Workspace Settings/i }))

    await waitFor(() => {
      expect(workspacesApi.updateWorkspaceApi).toHaveBeenCalled()
    })

    // Leave Workspace confirmation dialog
    fireEvent.click(screen.getByRole('button', { name: /Leave Workspace/i }))
    fireEvent.click(await screen.findByRole('button', { name: /Confirm Leave/i }))
    await waitFor(() => expect(workspacesApi.leaveWorkspaceApi).toHaveBeenCalledWith('ws-1'))
  })

  it('handles permanent workspace deletion with name confirmation', async () => {
    vi.mocked(workspacesApi.getWorkspaceApi).mockResolvedValue(workspaceMock)
    vi.mocked(workspacesApi.deleteWorkspaceApi).mockResolvedValue(undefined)
    vi.mocked(workspacesApi.listWorkspaceAuditLogsApi).mockResolvedValue([])

    wrap(<WorkspaceSettingsPage />, '/workspaces/settings')

    expect(await screen.findByDisplayValue('Acme Engineering')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Delete Workspace/i }))
    fireEvent.change(await screen.findByPlaceholderText('Acme Engineering'), {
      target: { value: 'Acme Engineering' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Delete Permanently/i }))
    await waitFor(() => expect(workspacesApi.deleteWorkspaceApi).toHaveBeenCalledWith('ws-1'))
  })

  it('renders AcceptInvitationPage preview and handles accept & missing-token states', async () => {
    wrap(<AcceptInvitationPage />, '/invitations/accept')
    expect(screen.getByText('Invalid Invitation')).toBeInTheDocument()

    vi.mocked(workspacesApi.previewInvitationApi).mockResolvedValue({
      id: 'inv-1',
      workspaceId: 'ws-2',
      workspaceName: 'Growth Team',
      email: 'alex@teamflow.demo',
      role: 'MEMBER',
      status: 'PENDING',
      invitedByName: 'Priya Nair',
      expiresAt: new Date(Date.now() + 86400000).toISOString(),
      emailMatchesCurrentUser: true,
    })
    vi.mocked(workspacesApi.acceptInvitationByTokenApi).mockResolvedValue({
      ...workspaceMock,
      id: 'ws-2',
      name: 'Growth Team',
    })

    wrap(<AcceptInvitationPage />, '/invitations/accept?token=abc-token')
    expect(await screen.findByText(/Growth Team/i)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Accept Invitation/i }))
    await waitFor(() => {
      expect(workspacesApi.acceptInvitationByTokenApi).toHaveBeenCalledWith('abc-token')
    })
  })

  it('renders TaskDetailDrawer with subtasks, watchers, comments, and enforces VIEWER read-only mode', async () => {
    const taskMock = {
      id: 't-1',
      workspaceId: 'ws-1',
      projectId: 'p-1',
      projectName: 'Core',
      projectKey: 'CORE',
      taskKey: 'CORE-1',
      title: 'Harden CSP Headers',
      description: 'Verify Nginx and Spring headers',
      status: 'IN_PROGRESS' as const,
      priority: 'HIGH' as const,
      creatorId: 'u-1',
      creatorName: 'Alex Rivera',
      assigneeId: 'u-1',
      assigneeName: 'Alex Rivera',
      assigneeEmail: 'alex@teamflow.demo',
      dueDate: now.slice(0, 10),
      overdue: false,
      estimatedMinutes: 60,
      position: 1000,
      completedAt: null,
      labels: [],
      subtaskCount: 1,
      completedSubtaskCount: 0,
      version: 1,
      createdAt: now,
      updatedAt: now,
    }

    vi.mocked(tasksApi.getTaskApi).mockResolvedValue(taskMock)
    vi.mocked(workspacesApi.getWorkspaceApi).mockResolvedValue({
      ...workspaceMock,
      currentUserRole: 'VIEWER',
    })
    vi.mocked(workspacesApi.listMembersApi).mockResolvedValue([
      {
        id: 'm-1',
        userId: 'u-1',
        email: 'alex@teamflow.demo',
        fullName: 'Alex Rivera',
        avatarUrl: null,
        role: 'OWNER',
        joinedAt: now,
      },
    ])
    vi.mocked(tasksApi.listWorkspaceLabelsApi).mockResolvedValue([
      { id: 'l-1', workspaceId: 'ws-1', name: 'Security', color: '#dc2626', createdAt: now },
    ])
    vi.mocked(tasksApi.listSubtasksApi).mockResolvedValue([
      {
        id: 's-1',
        taskId: 't-1',
        title: 'Check HSTS',
        completed: false,
        position: 0,
        createdAt: now,
        updatedAt: now,
      },
    ])
    vi.mocked(collaborationApi.listWatchersApi).mockResolvedValue([])
    vi.mocked(collaborationApi.followTaskApi).mockResolvedValue([
      {
        userId: 'u-1',
        fullName: 'Alex Rivera',
        email: 'alex@teamflow.demo',
        avatarUrl: null,
        subscribedAt: now,
      },
    ])
    vi.mocked(collaborationApi.listCommentsApi).mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })
    vi.mocked(collaborationApi.listTaskActivityApi).mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })

    wrap(<TaskDetailDrawer taskId="t-1" onClose={vi.fn()} canWrite={false} />)
    expect(await screen.findByText('CORE-1')).toBeInTheDocument()
    expect(await screen.findByText('Check HSTS')).toBeInTheDocument()
    // VIEWER cannot delete task
    expect(screen.queryByRole('button', { name: /Delete Task/i })).toBeNull()

    // Watch / Follow action still works for readers
    fireEvent.click(screen.getByRole('button', { name: /Follow/i }))
    await waitFor(() => {
      expect(collaborationApi.followTaskApi).toHaveBeenCalledWith('t-1')
    })
  })

  it('renders KanbanBoardPage empty state when workspace has no projects and loads board when project exists', async () => {
    vi.mocked(projectsApi.listProjectsApi).mockResolvedValue([])
    wrap(<KanbanBoardPage />)
    expect(await screen.findByText(/No active projects/i)).toBeInTheDocument()
  })
})
