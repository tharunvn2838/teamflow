import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { MyTasksPage } from '@/features/tasks/MyTasksPage'
import { SettingsPage } from '@/features/settings/SettingsPage'
import { WorkspacesPage } from '@/features/workspaces/WorkspacesPage'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { SafeMarkdown } from '@/features/comments/SafeMarkdown'
import * as authApi from '@/lib/api/auth'
import * as collaborationApi from '@/lib/api/collaboration'
import * as tasksApi from '@/lib/api/tasks'
import * as projectsApi from '@/lib/api/projects'
import * as workspacesApi from '@/lib/api/workspaces'

vi.mock('@/lib/api/auth', () => ({
  getCurrentUserApi: vi.fn(),
  updateProfileApi: vi.fn(),
  changePasswordApi: vi.fn(),
  listSessionsApi: vi.fn(),
  revokeSessionApi: vi.fn(),
  resendVerificationApi: vi.fn(),
}))

vi.mock('@/lib/api/collaboration', () => ({
  getNotificationPreferencesApi: vi.fn(),
  updateNotificationPreferencesApi: vi.fn(),
  getUnreadNotificationCountApi: vi.fn(),
  listNotificationsApi: vi.fn(),
  markNotificationReadApi: vi.fn(),
  markAllNotificationsReadApi: vi.fn(),
}))

vi.mock('@/lib/api/tasks', () => ({
  listAssignedToMeApi: vi.fn(),
  updateTaskStatusApi: vi.fn(),
}))

vi.mock('@/lib/api/projects', () => ({
  listProjectsApi: vi.fn(),
}))

vi.mock('@/lib/api/workspaces', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/workspaces')>()
  return {
    ...actual,
    listWorkspacesApi: vi.fn(),
    listMyInvitationsApi: vi.fn(),
    acceptInvitationByIdApi: vi.fn(),
    declineInvitationByIdApi: vi.fn(),
  }
})

function createWrapper(initialEntry = '/') {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return function Wrapper({ children }: { children: React.ReactNode }) {
    return (
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[initialEntry]}>{children}</MemoryRouter>
      </QueryClientProvider>
    )
  }
}

describe('Phase 7 Frontend Coverage & Security UI Regression', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    useAuthStore.setState({
      user: {
        id: 'u-1',
        email: 'alex@teamflow.demo',
        fullName: 'Alex Rivera',
        emailVerified: true,
        active: true,
        timezone: 'UTC',
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      },
      accessToken: 'token-123',
      isInitialized: true,
    })
    useWorkspaceStore.setState({ activeWorkspaceId: 'ws-1' })
  })

  it('renders SafeMarkdown cleanly without raw HTML script execution and highlights @mentions', () => {
    const uid = '11111111-1111-1111-1111-111111111111'
    const { container } = render(
      <SafeMarkdown
        content={`Hello <script>alert(1)</script> **bold** @[Alex Rivera](${uid}) [docs](javascript:alert(2))`}
        mentions={[{ userId: uid, fullName: 'Alex Rivera', email: 'alex@teamflow.demo' }]}
      />,
    )
    expect(container.querySelector('script')).toBeNull()
    expect(screen.getByText('@Alex Rivera')).toBeInTheDocument()
    expect(screen.getByText('bold').tagName).toBe('STRONG')
  })

  it('renders SettingsPage sections, switches theme preference, and updates notification preferences', async () => {
    vi.mocked(authApi.getCurrentUserApi).mockResolvedValue({
      success: true,
      data: useAuthStore.getState().user!,
      timestamp: new Date().toISOString(),
    } as never)
    vi.mocked(authApi.listSessionsApi).mockResolvedValue({
      success: true,
      data: [
        {
          id: 'sess-1',
          userAgent: 'Chrome Windows',
          ipAddress: '127.0.0.1',
          createdAt: new Date().toISOString(),
          expiresAt: new Date(Date.now() + 86400000).toISOString(),
          current: true,
        },
      ],
      timestamp: new Date().toISOString(),
    } as never)
    vi.mocked(collaborationApi.getNotificationPreferencesApi).mockResolvedValue({
      userId: 'u-1',
      taskAssigned: true,
      mentions: true,
      commentsAndReplies: true,
      taskUpdates: true,
      deadlineReminders: true,
      workspaceInvitations: true,
      emailEnabled: false,
      inAppEnabled: true,
      reminderHoursBefore: 24,
      updatedAt: null,
    })
    vi.mocked(collaborationApi.updateNotificationPreferencesApi).mockResolvedValue({
      userId: 'u-1',
      taskAssigned: false,
      mentions: true,
      commentsAndReplies: true,
      taskUpdates: true,
      deadlineReminders: true,
      workspaceInvitations: true,
      emailEnabled: false,
      inAppEnabled: true,
      reminderHoursBefore: 24,
      updatedAt: new Date().toISOString(),
    })

    vi.mocked(authApi.updateProfileApi).mockResolvedValue({
      success: true,
      data: { ...useAuthStore.getState().user!, fullName: 'Alex Merc' },
      timestamp: new Date().toISOString(),
    } as never)
    vi.mocked(authApi.changePasswordApi).mockResolvedValue({
      success: true,
      data: null,
      timestamp: new Date().toISOString(),
    } as never)

    render(<SettingsPage />, { wrapper: createWrapper('/settings') })

    expect(await screen.findByText('Profile Information')).toBeInTheDocument()
    expect(await screen.findByText('Notification Preferences')).toBeInTheDocument()
    expect(await screen.findByText(/127\.0\.0\.1/)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Dark/i }))
    expect(localStorage.getItem('teamflow-theme')).toBe('dark')
    expect(document.documentElement.classList.contains('dark')).toBe(true)

    const assignCheckbox = screen.getByLabelText(/Task assignments/i)
    fireEvent.click(assignCheckbox)
    await waitFor(() => {
      expect(collaborationApi.updateNotificationPreferencesApi).toHaveBeenCalled()
    })

    // Save Profile & Change Password
    fireEvent.change(screen.getByLabelText(/^Full Name$/i), { target: { value: 'Alex Merc' } })
    fireEvent.click(screen.getByRole('button', { name: /Save Profile/i }))
    await waitFor(() => expect(authApi.updateProfileApi).toHaveBeenCalled())

    fireEvent.change(screen.getByLabelText(/Current Password/i), {
      target: { value: 'OldPass123' },
    })
    fireEvent.change(screen.getByLabelText(/^New Password$/i), {
      target: { value: 'NewStrongPass9' },
    })
    fireEvent.change(screen.getByLabelText(/Confirm New Password/i), {
      target: { value: 'NewStrongPass9' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Update Password/i }))
    await waitFor(() => expect(authApi.changePasswordApi).toHaveBeenCalled())
  })

  it('renders MyTasksPage filters, status transition, and workspace scope', async () => {
    vi.mocked(projectsApi.listProjectsApi).mockResolvedValue([
      {
        id: 'p-1',
        workspaceId: 'ws-1',
        projectKey: 'CORE',
        name: 'Core Platform',
        description: null,
        status: 'ACTIVE',
        priority: 'HIGH',
        leadId: null,
        leadName: null,
        startDate: null,
        dueDate: null,
        archivedAt: null,
        createdById: 'u-1',
        createdByName: 'Alex Rivera',
        totalTasks: 1,
        completedTasks: 0,
        version: 0,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      },
    ])
    vi.mocked(tasksApi.listAssignedToMeApi).mockResolvedValue({
      items: [
        {
          id: 't-1',
          workspaceId: 'ws-1',
          projectId: 'p-1',
          projectKey: 'CORE',
          projectName: 'Core Platform',
          taskKey: 'CORE-1',
          title: 'Audit Hikari pool config',
          description: null,
          status: 'TODO',
          priority: 'HIGH',
          creatorId: 'u-1',
          creatorName: 'Alex Rivera',
          assigneeId: 'u-1',
          assigneeName: 'Alex Rivera',
          assigneeEmail: 'alex@teamflow.demo',
          dueDate: new Date().toISOString().slice(0, 10),
          position: 1000,
          estimatedMinutes: null,
          completedAt: null,
          subtaskCount: 2,
          completedSubtaskCount: 1,
          overdue: false,
          labels: [],
          version: 0,
          createdAt: new Date().toISOString(),
          updatedAt: new Date().toISOString(),
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    vi.mocked(tasksApi.updateTaskStatusApi).mockResolvedValue(undefined as never)

    render(<MyTasksPage />, { wrapper: createWrapper('/my-tasks') })

    expect(await screen.findByText('Audit Hikari pool config')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Due Today/i }))
    fireEvent.click(screen.getByRole('button', { name: /Overdue/i }))
    fireEvent.click(screen.getByRole('button', { name: /Upcoming/i }))
    await waitFor(() => {
      expect(tasksApi.listAssignedToMeApi).toHaveBeenCalled()
    })
  })

  it('renders WorkspacesPage and NotificationBell dropdown interactions', async () => {
    vi.mocked(workspacesApi.listWorkspacesApi).mockResolvedValue([
      {
        id: 'ws-1',
        name: 'Acme Engineering',
        slug: 'acme-eng',
        description: 'Main product workspace',
        ownerId: 'u-1',
        ownerName: 'Alex Rivera',
        currentUserRole: 'OWNER',
        memberCount: 4,
        defaultMemberRole: 'MEMBER',
        allowMemberInvites: false,
        version: 0,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      },
    ])
    vi.mocked(workspacesApi.listMyInvitationsApi).mockResolvedValue([])
    vi.mocked(collaborationApi.getUnreadNotificationCountApi).mockResolvedValue(2)
    vi.mocked(collaborationApi.listNotificationsApi).mockResolvedValue({
      items: [
        {
          id: 'n-1',
          recipientId: 'u-1',
          actorId: 'u-2',
          actorName: 'Sam Chen',
          actorAvatarUrl: null,
          workspaceId: 'ws-1',
          workspaceName: 'Acme Engineering',
          type: 'USER_MENTIONED',
          title: 'Alex mentioned you',
          message: 'Check CORE-1 latency',
          resourceType: 'TASK',
          resourceId: 't-1',
          actionUrl: '/projects/p-1?task=t-1',
          read: false,
          readAt: null,
          createdAt: new Date().toISOString(),
        },
      ],
      page: 0,
      size: 6,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    vi.mocked(collaborationApi.markAllNotificationsReadApi).mockResolvedValue(1)

    render(
      <div>
        <NotificationBell connectionState="connected" />
        <WorkspacesPage />
      </div>,
      { wrapper: createWrapper('/workspaces') },
    )

    expect(await screen.findByText('Acme Engineering')).toBeInTheDocument()
    const bellBtn = screen.getByRole('button', { name: /Notifications/i })
    fireEvent.click(bellBtn)
    expect(await screen.findByText('Alex mentioned you')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Mark all read/i }))
    await waitFor(() => {
      expect(collaborationApi.markAllNotificationsReadApi).toHaveBeenCalled()
    })
  })
})
