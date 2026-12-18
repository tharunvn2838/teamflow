import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ErrorBoundary } from '@/components/common/ErrorBoundary'
import { useAuthStore } from '@/features/auth/authStore'
import { PublicOnlyRoute } from '@/features/auth/PublicOnlyRoute'
import { RegisterPage } from '@/features/auth/RegisterPage'
import { NotificationsPage } from '@/features/notifications/NotificationsPage'
import { ProjectMilestonesPanel } from '@/features/projects/ProjectMilestonesPanel'
import { CommandPalette } from '@/features/search/CommandPalette'
import { TeamMembersPage } from '@/features/workspaces/TeamMembersPage'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { useUiStore } from '@/stores/uiStore'
import * as authApi from '@/lib/api/auth'
import * as collabApi from '@/lib/api/collaboration'
import * as projectsApi from '@/lib/api/projects'
import * as tasksApi from '@/lib/api/tasks'
import * as workspacesApi from '@/lib/api/workspaces'

vi.mock('@/lib/api/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/auth')>()
  return { ...actual, registerApi: vi.fn() }
})

vi.mock('@/lib/api/workspaces', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/workspaces')>()
  return {
    ...actual,
    getWorkspaceApi: vi.fn(),
    listWorkspacesApi: vi.fn(),
    listMembersApi: vi.fn(),
    listWorkspaceInvitationsApi: vi.fn(),
    inviteMemberApi: vi.fn(),
    updateMemberRoleApi: vi.fn(),
    removeMemberApi: vi.fn(),
    transferOwnershipApi: vi.fn(),
    resendInvitationApi: vi.fn(),
    revokeInvitationApi: vi.fn(),
  }
})

vi.mock('@/lib/api/projects', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/projects')>()
  return { ...actual, listProjectsApi: vi.fn() }
})

vi.mock('@/lib/api/tasks', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/tasks')>()
  return { ...actual, listWorkspaceTasksApi: vi.fn() }
})

vi.mock('@/lib/api/collaboration', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/collaboration')>()
  return {
    ...actual,
    listProjectMilestonesApi: vi.fn(),
    createMilestoneApi: vi.fn(),
    updateMilestoneApi: vi.fn(),
    deleteMilestoneApi: vi.fn(),
    listNotificationsApi: vi.fn(),
    markNotificationReadApi: vi.fn(),
    markAllNotificationsReadApi: vi.fn(),
    deleteNotificationApi: vi.fn(),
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
          <Route path="/" element={ui} />
          <Route path="*" element={ui} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

function ThrowOnce(): React.ReactElement {
  throw new Error('Synthetic boundary crash')
}

describe('Phase 7 Extended UI, Milestones, Team, Notifications, Search & Stores Coverage', () => {
  const now = new Date().toISOString()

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
    useUiStore.setState({
      sidebarCollapsed: false,
      projectViewMode: 'board',
      commandPaletteOpen: false,
      quickCreateTaskOpen: false,
    })
  })

  it('persists UI store preferences and renders ErrorBoundary fallback on crash', () => {
    useUiStore.getState().toggleSidebar()
    expect(useUiStore.getState().sidebarCollapsed).toBe(true)
    useUiStore.getState().setSidebarCollapsed(false)
    expect(useUiStore.getState().sidebarCollapsed).toBe(false)
    useUiStore.getState().setProjectViewMode('list')
    expect(localStorage.getItem('teamflow-project-view')).toBe('list')
    useUiStore.getState().setCommandPaletteOpen(true)
    useUiStore.getState().setQuickCreateTaskOpen(true)
    expect(useUiStore.getState().commandPaletteOpen).toBe(true)
    expect(useUiStore.getState().quickCreateTaskOpen).toBe(true)

    const spy = vi.spyOn(console, 'error').mockImplementation(() => {})
    render(
      <ErrorBoundary>
        <ThrowOnce />
      </ErrorBoundary>,
    )
    expect(screen.getByText('Something went wrong')).toBeInTheDocument()
    expect(screen.getByText('Synthetic boundary crash')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Reload Application/i })).toBeInTheDocument()
    spy.mockRestore()
  })

  it('handles RegisterPage validation, submission, error alert, and PublicOnlyRoute', async () => {
    // PublicOnlyRoute redirects authenticated user to /
    wrap(
      <Routes>
        <Route path="/" element={<div>Dashboard Home</div>} />
        <Route element={<PublicOnlyRoute />}>
          <Route path="/register" element={<RegisterPage />} />
        </Route>
      </Routes>,
      '/register',
    )
    expect(screen.getByText('Dashboard Home')).toBeInTheDocument()

    // Unauthenticated renders RegisterPage cleanly
    useAuthStore.setState({ accessToken: null, user: null, isInitialized: true })
    vi.mocked(authApi.registerApi).mockRejectedValueOnce(new Error('Email already registered'))

    wrap(<RegisterPage />, '/register')
    fireEvent.change(screen.getByLabelText(/Full Name/i), { target: { value: 'Sam Taylor' } })
    fireEvent.change(screen.getByLabelText(/Work Email/i), {
      target: { value: 'sam@teamflow.local' },
    })
    fireEvent.change(screen.getByLabelText(/^Password$/i), { target: { value: 'StrongPass1' } })
    fireEvent.change(screen.getByLabelText(/Confirm Password/i), {
      target: { value: 'StrongPass1' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Email already registered')

    vi.mocked(authApi.registerApi).mockResolvedValueOnce({
      success: true,
      message: 'Created',
      data: {
        id: 'u-9',
        email: 'sam@teamflow.local',
        fullName: 'Sam Taylor',
        emailVerified: false,
        active: true,
        timezone: 'UTC',
        createdAt: now,
        updatedAt: now,
      },
      timestamp: now,
    })
    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }))
    expect(await screen.findByText(/Verification link issued/i)).toBeInTheDocument()
  })

  it('creates, toggles, and deletes milestones in ProjectMilestonesPanel', async () => {
    const milestone = {
      id: 'ms-1',
      projectId: 'p-1',
      projectKey: 'CORE',
      projectName: 'Core Platform',
      workspaceId: 'ws-1',
      title: 'Beta Release',
      description: null,
      targetDate: '2026-12-30',
      completed: false,
      completedAt: null,
      createdById: 'u-1',
      createdByName: 'Alex Rivera',
      version: 0,
      createdAt: now,
      updatedAt: now,
    }
    vi.mocked(collabApi.listProjectMilestonesApi).mockResolvedValue([milestone])
    vi.mocked(collabApi.createMilestoneApi).mockResolvedValue({
      ...milestone,
      id: 'ms-2',
      title: 'GA Launch',
    })
    vi.mocked(collabApi.updateMilestoneApi).mockResolvedValue({ ...milestone, completed: true })
    vi.mocked(collabApi.deleteMilestoneApi).mockResolvedValue(undefined)

    wrap(<ProjectMilestonesPanel projectId="p-1" canManage={true} />)
    expect(await screen.findByText('Beta Release')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Toggle milestone Beta Release/i }))
    await waitFor(() =>
      expect(collabApi.updateMilestoneApi).toHaveBeenCalledWith('ms-1', { completed: true }),
    )

    fireEvent.change(screen.getByPlaceholderText(/New milestone title/i), {
      target: { value: 'GA Launch' },
    })
    fireEvent.change(screen.getByLabelText(/Milestone target date/i), {
      target: { value: '2026-12-31' },
    })
    fireEvent.click(screen.getByRole('button', { name: /^Add$/i }))
    await waitFor(() =>
      expect(collabApi.createMilestoneApi).toHaveBeenCalledWith('p-1', {
        title: 'GA Launch',
        targetDate: '2026-12-31',
      }),
    )

    fireEvent.click(screen.getByRole('button', { name: /Delete milestone Beta Release/i }))
    expect(await screen.findByText(/Delete Milestone/i)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /^Delete$/i }))
    await waitFor(() => expect(collabApi.deleteMilestoneApi).toHaveBeenCalledWith('ms-1'))
  })

  it('filters, marks read, marks all read, and deletes in NotificationsPage', async () => {
    vi.mocked(collabApi.listNotificationsApi).mockResolvedValue({
      items: [
        {
          id: 'n-1',
          recipientId: 'u-1',
          workspaceId: 'ws-1',
          workspaceName: 'Acme Engineering',
          actorId: 'u-2',
          actorName: 'Bob Chen',
          actorAvatarUrl: null,
          type: 'USER_MENTIONED',
          title: 'Bob mentioned you on CORE-1',
          message: 'Please review ASAP',
          resourceType: 'TASK',
          resourceId: 't-1',
          actionUrl: '/tasks/t-1',
          read: false,
          readAt: null,
          createdAt: now,
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    vi.mocked(collabApi.markNotificationReadApi).mockResolvedValue({} as never)
    vi.mocked(collabApi.markAllNotificationsReadApi).mockResolvedValue(1)
    vi.mocked(collabApi.deleteNotificationApi).mockResolvedValue(undefined)

    wrap(<NotificationsPage />, '/notifications')
    expect(await screen.findByText(/Bob mentioned you on CORE-1/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /Mark Bob mentioned you on CORE-1 read/i }))
    await waitFor(() =>
      expect(collabApi.markNotificationReadApi).toHaveBeenCalledWith('n-1', expect.anything()),
    )

    fireEvent.click(screen.getByRole('button', { name: /Mark all read/i }))
    await waitFor(() => expect(collabApi.markAllNotificationsReadApi).toHaveBeenCalled())

    fireEvent.click(screen.getByRole('button', { name: /Dismiss Bob mentioned you on CORE-1/i }))
    await waitFor(() =>
      expect(collabApi.deleteNotificationApi).toHaveBeenCalledWith('n-1', expect.anything()),
    )

    fireEvent.click(screen.getByRole('tab', { name: /Unread Only/i }))
    await waitFor(() =>
      expect(collabApi.listNotificationsApi).toHaveBeenCalledWith(
        expect.objectContaining({ unreadOnly: true }),
      ),
    )
  })

  it('manages members, role updates, invitations, removal, and ownership transfer in TeamMembersPage', async () => {
    vi.mocked(workspacesApi.getWorkspaceApi).mockResolvedValue({
      id: 'ws-1',
      name: 'Acme Engineering',
      slug: 'acme-eng',
      description: 'Core',
      ownerId: 'u-1',
      ownerName: 'Alex Rivera',
      currentUserRole: 'OWNER',
      defaultMemberRole: 'MEMBER',
      allowMemberInvites: false,
      memberCount: 2,
      version: 0,
      createdAt: now,
      updatedAt: now,
    })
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
      {
        id: 'm-2',
        userId: 'u-2',
        fullName: 'Sara Lin',
        email: 'sara@teamflow.local',
        avatarUrl: null,
        role: 'MEMBER',
        joinedAt: now,
      },
    ])
    vi.mocked(workspacesApi.listWorkspaceInvitationsApi).mockResolvedValue([
      {
        id: 'inv-1',
        workspaceId: 'ws-1',
        workspaceName: 'Acme Engineering',
        email: 'new@teamflow.local',
        role: 'VIEWER',
        status: 'PENDING',
        invitedByName: 'Alex Rivera',
        invitedByEmail: 'alex@teamflow.local',
        expiresAt: now,
        createdAt: now,
      },
    ])
    vi.mocked(workspacesApi.updateMemberRoleApi).mockResolvedValue({
      id: 'm-2',
      userId: 'u-2',
      fullName: 'Sara Lin',
      email: 'sara@teamflow.local',
      avatarUrl: null,
      role: 'ADMIN',
      joinedAt: now,
    })
    vi.mocked(workspacesApi.inviteMemberApi).mockResolvedValue({
      id: 'inv-2',
      workspaceId: 'ws-1',
      workspaceName: 'Acme Engineering',
      email: 'taylor@teamflow.local',
      role: 'MEMBER',
      status: 'PENDING',
      invitedByName: 'Alex Rivera',
      invitedByEmail: 'alex@teamflow.local',
      expiresAt: now,
      createdAt: now,
    })
    vi.mocked(workspacesApi.resendInvitationApi).mockResolvedValue({
      id: 'inv-1',
      workspaceId: 'ws-1',
      workspaceName: 'Acme Engineering',
      email: 'new@teamflow.local',
      role: 'VIEWER',
      status: 'PENDING',
      invitedByName: 'Alex Rivera',
      invitedByEmail: 'alex@teamflow.local',
      expiresAt: now,
      createdAt: now,
    })
    vi.mocked(workspacesApi.revokeInvitationApi).mockResolvedValue(undefined)
    vi.mocked(workspacesApi.removeMemberApi).mockResolvedValue(undefined)
    vi.mocked(workspacesApi.transferOwnershipApi).mockResolvedValue({} as never)

    wrap(<TeamMembersPage />, '/members')
    expect(await screen.findByText('Sara Lin')).toBeInTheDocument()
    expect(await screen.findByText('new@teamflow.local')).toBeInTheDocument()

    // Change role selector
    const roleSelect = screen.getByLabelText(/Role for Sara Lin/i)
    fireEvent.change(roleSelect, { target: { value: 'ADMIN' } })
    await waitFor(() =>
      expect(workspacesApi.updateMemberRoleApi).toHaveBeenCalledWith('ws-1', 'm-2', 'ADMIN'),
    )

    // Remove member dialog & confirm
    fireEvent.click(screen.getByRole('button', { name: /Remove Sara Lin/i }))
    fireEvent.click(await screen.findByRole('button', { name: /Confirm Remove/i }))
    await waitFor(() => expect(workspacesApi.removeMemberApi).toHaveBeenCalledWith('ws-1', 'm-2'))

    // Transfer ownership dialog & confirm
    fireEvent.click(screen.getByRole('button', { name: /Transfer Owner/i }))
    fireEvent.click(await screen.findByRole('button', { name: /Confirm Transfer/i }))
    await waitFor(() =>
      expect(workspacesApi.transferOwnershipApi).toHaveBeenCalledWith('ws-1', 'm-2'),
    )

    // Resend & revoke invitation
    fireEvent.click(screen.getByRole('button', { name: /^Resend$/i }))
    await waitFor(() =>
      expect(workspacesApi.resendInvitationApi).toHaveBeenCalledWith('ws-1', 'inv-1'),
    )
    fireEvent.click(screen.getByRole('button', { name: /^Revoke$/i }))
    await waitFor(() =>
      expect(workspacesApi.revokeInvitationApi).toHaveBeenCalledWith('ws-1', 'inv-1'),
    )

    // Open Invite dialog & submit
    fireEvent.click(screen.getByRole('button', { name: /Invite Member/i }))
    fireEvent.change(await screen.findByLabelText(/Email Address/i), {
      target: { value: 'taylor@teamflow.local' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Send Invitation/i }))
    await waitFor(() =>
      expect(workspacesApi.inviteMemberApi).toHaveBeenCalledWith('ws-1', {
        email: 'taylor@teamflow.local',
        role: 'MEMBER',
      }),
    )

    // CommandPalette keyboard shortcut & navigation
    vi.mocked(workspacesApi.listWorkspacesApi).mockResolvedValue([])
    vi.mocked(projectsApi.listProjectsApi).mockResolvedValue([])
    vi.mocked(tasksApi.listWorkspaceTasksApi).mockResolvedValue({
      items: [],
      page: 0,
      size: 8,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })

    const onCreateProject = vi.fn()
    wrap(<CommandPalette onCreateProject={onCreateProject} />)
    fireEvent.keyDown(window, { key: 'k', ctrlKey: true })
    const paletteInput = await screen.findByLabelText(/Command palette search/i)
    fireEvent.change(paletteInput, { target: { value: 'Settings' } })
    fireEvent.keyDown(paletteInput, { key: 'ArrowDown' })
    fireEvent.keyDown(paletteInput, { key: 'Enter' })
  })
})
