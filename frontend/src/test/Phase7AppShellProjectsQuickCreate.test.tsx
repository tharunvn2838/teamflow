import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AppShell } from '@/components/layout/AppShell'
import { useAuthStore } from '@/features/auth/authStore'
import { ProjectsPage } from '@/features/projects/ProjectsPage'
import { QuickCreateTaskDialog } from '@/features/tasks/QuickCreateTaskDialog'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import * as authApi from '@/lib/api/auth'
import * as collabApi from '@/lib/api/collaboration'
import * as projectsApi from '@/lib/api/projects'
import * as tasksApi from '@/lib/api/tasks'
import * as workspacesApi from '@/lib/api/workspaces'

vi.mock('@/hooks/useRealtimeNotifications', () => ({
  useRealtimeNotifications: () => 'connected',
}))

vi.mock('@/lib/api/auth', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/auth')>()
  return { ...actual, logoutApi: vi.fn() }
})

vi.mock('@/lib/api/workspaces', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/workspaces')>()
  return {
    ...actual,
    listWorkspacesApi: vi.fn(),
    getWorkspaceApi: vi.fn(),
    listMembersApi: vi.fn(),
  }
})

vi.mock('@/lib/api/projects', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/projects')>()
  return {
    ...actual,
    listProjectsApi: vi.fn(),
    createProjectApi: vi.fn(),
    updateProjectApi: vi.fn(),
    archiveProjectApi: vi.fn(),
    restoreProjectApi: vi.fn(),
    deleteProjectApi: vi.fn(),
  }
})

vi.mock('@/lib/api/tasks', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/tasks')>()
  return {
    ...actual,
    listWorkspaceLabelsApi: vi.fn(),
    createTaskApi: vi.fn(),
    listWorkspaceTasksApi: vi.fn(),
  }
})

vi.mock('@/lib/api/collaboration', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/collaboration')>()
  return {
    ...actual,
    getUnreadNotificationCountApi: vi.fn(),
    listNotificationsApi: vi.fn(),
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
          <Route path="/login" element={<div>Login View</div>} />
          <Route element={ui}>
            <Route path="/" element={<div>Dashboard Body</div>} />
            <Route path="/projects/:projectId" element={<div>Project Detail Body</div>} />
          </Route>
          <Route path="*" element={ui} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Phase 7 Projects Lifecycle, QuickCreateTask & AppShell Coverage', () => {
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

  const activeProject = {
    id: 'p-1',
    workspaceId: 'ws-1',
    projectKey: 'CORE',
    name: 'Core Platform',
    description: 'Platform',
    status: 'ACTIVE' as const,
    priority: 'HIGH' as const,
    leadId: 'u-1',
    leadName: 'Alex Rivera',
    startDate: '2026-12-01',
    dueDate: '2026-12-31',
    archivedAt: null,
    createdById: 'u-1',
    createdByName: 'Alex Rivera',
    totalTasks: 4,
    completedTasks: 2,
    version: 0,
    createdAt: now,
    updatedAt: now,
  }

  const archivedProject = {
    ...activeProject,
    id: 'p-2',
    projectKey: 'LEG',
    name: 'Legacy API',
    status: 'ARCHIVED' as const,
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
        emailVerified: false,
        active: true,
        timezone: 'UTC',
        createdAt: now,
        updatedAt: now,
      },
    })
    useWorkspaceStore.setState({ activeWorkspaceId: 'ws-1' })

    vi.mocked(workspacesApi.listWorkspacesApi).mockResolvedValue([workspace])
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
    vi.mocked(projectsApi.listProjectsApi).mockImplementation(async (_wsId, includeArchived) =>
      includeArchived ? [activeProject, archivedProject] : [activeProject],
    )
    vi.mocked(tasksApi.listWorkspaceLabelsApi).mockResolvedValue([
      { id: 'l-1', workspaceId: 'ws-1', name: 'Backend', color: '#2563EB', createdAt: now },
    ])
    vi.mocked(tasksApi.listWorkspaceTasksApi).mockResolvedValue({
      items: [],
      page: 0,
      size: 8,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })
    vi.mocked(collabApi.getUnreadNotificationCountApi).mockResolvedValue(1)
    vi.mocked(collabApi.listNotificationsApi).mockResolvedValue({
      items: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })
  })

  it('creates, edits, archives, restores, and deletes projects from ProjectsPage', async () => {
    vi.mocked(projectsApi.createProjectApi).mockResolvedValue({
      ...activeProject,
      id: 'p-3',
      projectKey: 'MOB',
      name: 'Mobile App',
    })
    vi.mocked(projectsApi.updateProjectApi).mockResolvedValue({
      ...activeProject,
      name: 'Core Platform V2',
    })
    vi.mocked(projectsApi.archiveProjectApi).mockResolvedValue(archivedProject)
    vi.mocked(projectsApi.restoreProjectApi).mockResolvedValue(activeProject)
    vi.mocked(projectsApi.deleteProjectApi).mockResolvedValue(undefined)

    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <ProjectsPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Core Platform')).toBeInTheDocument()

    // Archive active project
    fireEvent.click(screen.getByRole('button', { name: /Archive/i }))
    await waitFor(() => expect(projectsApi.archiveProjectApi).toHaveBeenCalledWith('ws-1', 'p-1'))

    // Create project dialog
    fireEvent.click(screen.getByRole('button', { name: /New Project/i }))
    fireEvent.change(await screen.findByLabelText(/Project Name/i), {
      target: { value: 'Mobile App' },
    })
    fireEvent.change(screen.getByLabelText(/^Key$/i), { target: { value: 'MOB' } })
    fireEvent.click(screen.getByRole('button', { name: /Create Project/i }))
    await waitFor(() =>
      expect(projectsApi.createProjectApi).toHaveBeenCalledWith(
        'ws-1',
        expect.objectContaining({ name: 'Mobile App', projectKey: 'MOB' }),
      ),
    )

    // Edit existing project
    fireEvent.click(screen.getByRole('button', { name: /^Edit$/i }))
    fireEvent.change(await screen.findByLabelText(/Project Name/i), {
      target: { value: 'Core Platform V2' },
    })
    fireEvent.click(screen.getByRole('button', { name: /^Save Project$/i }))
    await waitFor(() =>
      expect(projectsApi.updateProjectApi).toHaveBeenCalledWith(
        'ws-1',
        'p-1',
        expect.objectContaining({ name: 'Core Platform V2' }),
      ),
    )

    // Show archived toggle & restore
    const showArchived = screen.getByLabelText(/Show archived/i)
    fireEvent.click(showArchived)
    expect(await screen.findByText('Legacy API')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Restore/i }))
    await waitFor(() => expect(projectsApi.restoreProjectApi).toHaveBeenCalledWith('ws-1', 'p-2'))

    // Delete project confirm dialog
    fireEvent.click(screen.getByRole('button', { name: /Delete Core Platform/i }))
    fireEvent.click(await screen.findByRole('button', { name: /Delete Project/i }))
    await waitFor(() => expect(projectsApi.deleteProjectApi).toHaveBeenCalledWith('ws-1', 'p-1'))
  })

  it('submits QuickCreateTaskDialog with selected labels and assignee', async () => {
    vi.mocked(tasksApi.createTaskApi).mockResolvedValue({
      id: 't-new',
      workspaceId: 'ws-1',
      projectId: 'p-1',
      projectKey: 'CORE',
      projectName: 'Core Platform',
      taskKey: 'CORE-9',
      title: 'Quick Bugfix',
      description: null,
      status: 'TODO',
      priority: 'HIGH',
      creatorId: 'u-1',
      creatorName: 'Alex Rivera',
      assigneeId: 'u-1',
      assigneeName: 'Alex Rivera',
      assigneeEmail: 'alex@teamflow.local',
      dueDate: '2026-12-25',
      overdue: false,
      estimatedMinutes: 30,
      position: 0,
      completedAt: null,
      labels: [],
      subtaskCount: 0,
      completedSubtaskCount: 0,
      version: 0,
      createdAt: now,
      updatedAt: now,
    })

    const onOpenChange = vi.fn()
    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <QuickCreateTaskDialog
            open={true}
            onOpenChange={onOpenChange}
            defaultProjectId="p-1"
            defaultDueDate="2026-12-25"
          />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Backend')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Backend' }))
    fireEvent.change(screen.getByLabelText(/^Title$/i), { target: { value: 'Quick Bugfix' } })
    fireEvent.click(screen.getByRole('button', { name: /Create Task/i }))

    await waitFor(() =>
      expect(tasksApi.createTaskApi).toHaveBeenCalledWith(
        'p-1',
        expect.objectContaining({
          title: 'Quick Bugfix',
          dueDate: '2026-12-25',
          labelIds: ['l-1'],
        }),
      ),
    )
    expect(onOpenChange).toHaveBeenCalledWith(false)
  })

  it('renders AppShell sidebar, theme switch, mobile drawer, breadcrumbs, and logout', async () => {
    vi.mocked(authApi.logoutApi).mockResolvedValue({
      success: true,
      message: 'ok',
      data: null,
      timestamp: now,
    })

    wrap(<AppShell />, '/projects/p-1')
    expect(await screen.findByText('Project Detail Body')).toBeInTheDocument()
    expect(screen.getByText(/is not verified yet/i)).toBeInTheDocument()

    // Collapse sidebar & toggle theme
    fireEvent.click(screen.getByRole('button', { name: /Collapse sidebar/i }))
    fireEvent.click(screen.getByRole('button', { name: /Switch to dark mode/i }))

    // Open mobile navigation drawer
    fireEvent.click(screen.getByRole('button', { name: /Open navigation menu/i }))
    const mobileDialog = await screen.findByRole('dialog', { name: /Mobile navigation/i })
    expect(mobileDialog).toBeInTheDocument()
    const closeButtons = screen.getAllByRole('button', { name: /Close navigation menu/i })
    fireEvent.click(closeButtons[closeButtons.length - 1])

    // Open account menu & sign out
    fireEvent.click(screen.getByRole('button', { name: /Open account menu/i }))
    fireEvent.click(await screen.findByRole('menuitem', { name: /Sign out/i }))
    await waitFor(() => expect(screen.getByText('Login View')).toBeInTheDocument())
  })
})
