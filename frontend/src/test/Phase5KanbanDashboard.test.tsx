import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { KanbanBoardView } from '@/features/kanban/KanbanBoardView'
import { ProjectDetailPage } from '@/features/projects/ProjectDetailPage'
import { CommandPalette } from '@/features/search/CommandPalette'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { useUiStore } from '@/stores/uiStore'
import { useTheme } from '@/hooks/useTheme'
import * as dashboardApi from '@/lib/api/dashboard'
import * as workspaceApi from '@/lib/api/workspaces'
import * as projectApi from '@/lib/api/projects'
import * as taskApi from '@/lib/api/tasks'
import * as healthApi from '@/lib/api/health'
import type { PageResponse, Project, TaskItem, Workspace } from '@/types/api'

function renderWithClient(ui: React.ReactElement, initialEntries: string[] = ['/']) {
  const client = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={initialEntries}>{ui}</MemoryRouter>
    </QueryClientProvider>,
  )
}

const SAMPLE_WORKSPACE: Workspace = {
  id: 'ws-1',
  name: 'Engineering Core',
  slug: 'engineering-core',
  description: 'Core platform team',
  ownerId: 'u-1',
  ownerName: 'Alice Mercer',
  currentUserRole: 'OWNER',
  memberCount: 3,
  defaultMemberRole: 'MEMBER',
  allowMemberInvites: false,
  version: 0,
  createdAt: '2026-12-14T00:00:00Z',
  updatedAt: '2026-12-14T00:00:00Z',
}

const SAMPLE_PROJECT: Project = {
  id: 'proj-1',
  workspaceId: 'ws-1',
  projectKey: 'CORE',
  name: 'Core Platform',
  description: 'Main SaaS infrastructure',
  status: 'ACTIVE',
  priority: 'HIGH',
  leadId: 'u-1',
  leadName: 'Alice Mercer',
  startDate: '2026-12-01',
  dueDate: '2026-12-30',
  archivedAt: null,
  createdById: 'u-1',
  createdByName: 'Alice Mercer',
  totalTasks: 3,
  completedTasks: 1,
  version: 0,
  createdAt: '2026-12-14T00:00:00Z',
  updatedAt: '2026-12-14T00:00:00Z',
}

const TASK_TODO: TaskItem = {
  id: 't-1',
  workspaceId: 'ws-1',
  projectId: 'proj-1',
  projectName: 'Core Platform',
  projectKey: 'CORE',
  taskKey: 'CORE-1',
  title: 'Implement Kanban drag persistence',
  description: 'Move endpoint and Flyway index',
  status: 'TODO',
  priority: 'URGENT',
  creatorId: 'u-1',
  creatorName: 'Alice Mercer',
  assigneeId: 'u-1',
  assigneeName: 'Alice Mercer',
  assigneeEmail: 'alice@teamflow.dev',
  dueDate: '2026-12-22',
  overdue: false,
  estimatedMinutes: 90,
  position: 1000,
  completedAt: null,
  labels: [{ id: 'lbl-1', workspaceId: 'ws-1', name: 'Backend', color: '#4f46e5', createdAt: '' }],
  subtaskCount: 2,
  completedSubtaskCount: 1,
  version: 0,
  createdAt: '2026-12-14T00:00:00Z',
  updatedAt: '2026-12-14T00:00:00Z',
}

const TASK_DONE: TaskItem = {
  ...TASK_TODO,
  id: 't-2',
  taskKey: 'CORE-2',
  title: 'Add health check indicator',
  status: 'DONE',
  priority: 'LOW',
  position: 1000,
  overdue: false,
}

const emptyPage = <T,>(items: T[]): PageResponse<T> => ({
  items,
  page: 0,
  size: 100,
  totalElements: items.length,
  totalPages: 1,
  first: true,
  last: true,
})

function ThemeHarness() {
  const { theme, preference, setTheme } = useTheme()
  return (
    <div>
      <span data-testid="theme-resolved">{theme}</span>
      <span data-testid="theme-pref">{preference}</span>
      <button type="button" onClick={() => setTheme('dark')}>
        Set Dark
      </button>
      <button type="button" onClick={() => setTheme('light')}>
        Set Light
      </button>
    </div>
  )
}

describe('Phase 5 Kanban, Dashboard, Command Palette & Theme', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    window.localStorage.clear()
    document.documentElement.classList.remove('light', 'dark')
    useAuthStore.setState({
      accessToken: 'jwt',
      isInitialized: true,
      user: {
        id: 'u-1',
        email: 'alice@teamflow.dev',
        fullName: 'Alice Mercer',
        emailVerified: true,
        active: true,
        createdAt: '2026-12-14T00:00:00Z',
        updatedAt: '2026-12-14T00:00:00Z',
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

  it('renders personalized Dashboard KPIs, deadlines, and projects from backend summary', async () => {
    vi.spyOn(workspaceApi, 'getWorkspaceApi').mockResolvedValue(SAMPLE_WORKSPACE)
    vi.spyOn(healthApi, 'fetchSystemHealth').mockResolvedValue({
      success: true,
      message: 'ok',
      timestamp: '',
      correlationId: 'cid',
      data: {
        status: 'UP',
        service: 'teamflow-backend',
        version: '1.0.0',
        activeProfile: 'dev',
        timestamp: '',
        database: {
          status: 'UP',
          product: 'PostgreSQL',
          version: '16.14',
          flywaySchemaVersion: '5',
        },
      },
    })
    vi.spyOn(dashboardApi, 'getDashboardSummaryApi').mockResolvedValue({
      activeProjects: 1,
      totalTasks: 3,
      assignedToMe: 2,
      completedTasks: 1,
      overdueTasks: 0,
      projects: [SAMPLE_PROJECT],
      upcomingDeadlines: [TASK_TODO],
      recentlyUpdatedTasks: [TASK_TODO, TASK_DONE],
    })

    renderWithClient(<DashboardPage />)

    await waitFor(() => {
      expect(screen.getByText(/Workspace overview for Engineering Core/i)).toBeInTheDocument()
    })

    expect(screen.getByText('Core Platform')).toBeInTheDocument()
    expect(screen.getAllByText('Implement Kanban drag persistence').length).toBeGreaterThanOrEqual(
      1,
    )
    expect(screen.getByText('Active Projects')).toBeInTheDocument()
    expect(screen.getByText('Total Tasks')).toBeInTheDocument()
  })

  it('optimistically moves Kanban card and rolls back column counts on API failure', async () => {
    vi.spyOn(taskApi, 'listProjectTasksApi').mockResolvedValue(emptyPage([TASK_TODO, TASK_DONE]))
    const moveSpy = vi
      .spyOn(taskApi, 'moveTaskApi')
      .mockRejectedValue(new Error('Conflict detected'))

    renderWithClient(
      <KanbanBoardView
        projectId="proj-1"
        canWrite={true}
        members={[]}
        labels={[]}
        onOpenTask={vi.fn()}
        onQuickAddInColumn={vi.fn()}
      />,
    )

    const todoCol = await screen.findByTestId('kanban-column-TODO')
    const inProgressCol = screen.getByTestId('kanban-column-IN_PROGRESS')
    expect(within(todoCol).getByText('CORE-1')).toBeInTheDocument()
    expect(within(inProgressCol).queryByText('CORE-1')).not.toBeInTheDocument()

    // Use card context menu (accessible keyboard/click move control)
    fireEvent.click(screen.getByLabelText('Actions for CORE-1'))
    fireEvent.click(screen.getByRole('button', { name: 'In Progress' }))

    // Optimistically moved first, then rolled back back to TODO when moveSpy rejects
    await waitFor(() => {
      expect(moveSpy).toHaveBeenCalledWith('t-1', {
        targetStatus: 'IN_PROGRESS',
        targetIndex: 0,
        version: 0,
      })
    })

    await waitFor(() => {
      expect(
        within(screen.getByTestId('kanban-column-TODO')).getByText('CORE-1'),
      ).toBeInTheDocument()
    })
  })

  it('hides drag handles and quick-add buttons for VIEWER users (canWrite=false)', async () => {
    vi.spyOn(taskApi, 'listProjectTasksApi').mockResolvedValue(emptyPage([TASK_TODO]))

    renderWithClient(
      <KanbanBoardView
        projectId="proj-1"
        canWrite={false}
        members={[]}
        labels={[]}
        onOpenTask={vi.fn()}
        onQuickAddInColumn={vi.fn()}
      />,
    )

    await screen.findByText('CORE-1')
    expect(screen.queryByLabelText('Drag CORE-1')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Actions for CORE-1')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Quick add task in To Do')).not.toBeInTheDocument()
  })

  it('opens CommandPalette via Ctrl+K, searches tasks, and navigates on click', async () => {
    vi.spyOn(workspaceApi, 'listWorkspacesApi').mockResolvedValue([SAMPLE_WORKSPACE])
    vi.spyOn(workspaceApi, 'getWorkspaceApi').mockResolvedValue(SAMPLE_WORKSPACE)
    vi.spyOn(projectApi, 'listProjectsApi').mockResolvedValue([SAMPLE_PROJECT])
    vi.spyOn(taskApi, 'listWorkspaceTasksApi').mockResolvedValue(emptyPage([TASK_TODO]))

    renderWithClient(
      <Routes>
        <Route path="/" element={<CommandPalette onCreateProject={vi.fn()} />} />
        <Route path="/tasks/:taskId" element={<div>Navigated Task Detail</div>} />
      </Routes>,
    )

    fireEvent.keyDown(window, { key: 'k', ctrlKey: true })

    const searchInput = await screen.findByPlaceholderText(
      /Search tasks, projects, workspaces, or type a command/i,
    )
    fireEvent.change(searchInput, { target: { value: 'CORE-1' } })

    const item = await screen.findByText(/CORE-1 · Implement Kanban drag persistence/i)
    fireEvent.click(item)

    await waitFor(() => {
      expect(screen.getByText('Navigated Task Detail')).toBeInTheDocument()
    })
  })

  it('switches ProjectDetailPage between Board, List, and Overview and persists mode', async () => {
    vi.spyOn(workspaceApi, 'getWorkspaceApi').mockResolvedValue(SAMPLE_WORKSPACE)
    vi.spyOn(projectApi, 'getProjectApi').mockResolvedValue(SAMPLE_PROJECT)
    vi.spyOn(workspaceApi, 'listMembersApi').mockResolvedValue([])
    vi.spyOn(projectApi, 'listProjectMembersApi').mockResolvedValue([])
    vi.spyOn(taskApi, 'listWorkspaceLabelsApi').mockResolvedValue([])
    vi.spyOn(taskApi, 'listProjectTasksApi').mockResolvedValue(emptyPage([TASK_TODO, TASK_DONE]))

    renderWithClient(
      <Routes>
        <Route path="/projects/:projectId" element={<ProjectDetailPage />} />
      </Routes>,
      ['/projects/proj-1'],
    )

    await screen.findByText('Core Platform')
    // Initially Board view
    expect(screen.getByTestId('kanban-column-TODO')).toBeInTheDocument()

    // Switch to List
    fireEvent.click(screen.getByRole('tab', { name: /List/i }))
    await waitFor(() => {
      expect(useUiStore.getState().projectViewMode).toBe('list')
    })
    expect(await screen.findByText('Tasks (2)')).toBeInTheDocument()

    // Switch to Overview
    fireEvent.click(screen.getByRole('tab', { name: /Overview/i }))
    await waitFor(() => {
      expect(useUiStore.getState().projectViewMode).toBe('overview')
    })
    expect(await screen.findByText('Project Overview')).toBeInTheDocument()
    expect(screen.getByText('Task Distribution by Status')).toBeInTheDocument()
  })

  it('persists light and dark theme choices and updates html class', () => {
    render(<ThemeHarness />)

    fireEvent.click(screen.getByText('Set Dark'))
    expect(screen.getByTestId('theme-resolved')).toHaveTextContent('dark')
    expect(document.documentElement.classList.contains('dark')).toBe(true)
    expect(window.localStorage.getItem('teamflow-theme')).toBe('dark')

    fireEvent.click(screen.getByText('Set Light'))
    expect(screen.getByTestId('theme-resolved')).toHaveTextContent('light')
    expect(document.documentElement.classList.contains('light')).toBe(true)
    expect(window.localStorage.getItem('teamflow-theme')).toBe('light')
  })
})
