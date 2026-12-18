import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from '@/features/auth/authStore'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { SystemFoundationPage } from '@/features/health/SystemFoundationPage'
import { TaskDirectPage } from '@/features/tasks/TaskDirectPage'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import * as dashboardApi from '@/lib/api/dashboard'
import * as healthApi from '@/lib/api/health'
import * as tasksApi from '@/lib/api/tasks'
import * as workspacesApi from '@/lib/api/workspaces'

vi.mock('@/lib/api/health', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/health')>()
  return { ...actual, fetchSystemHealth: vi.fn() }
})

vi.mock('@/lib/api/dashboard', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/dashboard')>()
  return { ...actual, getDashboardSummaryApi: vi.fn() }
})

vi.mock('@/lib/api/workspaces', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/workspaces')>()
  return { ...actual, getWorkspaceApi: vi.fn() }
})

vi.mock('@/lib/api/tasks', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/lib/api/tasks')>()
  return { ...actual, getTaskApi: vi.fn() }
})

describe('Phase 7 System Health, Dashboard States & Direct Task Route Coverage', () => {
  const now = new Date().toISOString()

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
  })

  it('renders SystemFoundationPage error state and retries into live status cards', async () => {
    vi.mocked(healthApi.fetchSystemHealth)
      .mockRejectedValueOnce(new Error('Connection refused'))
      .mockRejectedValueOnce(new Error('Connection refused'))
      .mockResolvedValue({
        success: true,
        message: 'ok',
        timestamp: now,
        correlationId: 'corr-123',
        data: {
          status: 'UP',
          service: 'teamflow-backend',
          version: '1.0.0',
          activeProfile: 'dev',
          timestamp: now,
          database: {
            status: 'UP',
            product: 'PostgreSQL',
            version: '16.14',
            flywaySchemaVersion: 'V6',
          },
        },
      })

    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false, retryDelay: 0 } },
    })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <SystemFoundationPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText(/Backend Connectivity Error/i)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Retry Connection/i }))
    expect(await screen.findByText('teamflow-backend')).toBeInTheDocument()
    expect(screen.getByText(/Version V6/i)).toBeInTheDocument()
  })

  it('handles TaskDirectPage not-found state and navigation fallback', async () => {
    vi.mocked(tasksApi.getTaskApi).mockRejectedValue(new Error('Not found'))

    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false, retryDelay: 0 } },
    })
    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={['/tasks/t-missing']}>
          <Routes>
            <Route path="/" element={<div>Home Route</div>} />
            <Route path="/tasks/:taskId" element={<TaskDirectPage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText(/Task Not Found/i)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /Back to Dashboard/i }))
    expect(await screen.findByText('Home Route')).toBeInTheDocument()
  })

  it('renders DashboardPage KPIs, deadlines, project progress, and empty workspace onboarding', async () => {
    useWorkspaceStore.setState({ activeWorkspaceId: null })
    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false, retryDelay: 0 } },
    })
    const { rerender } = render(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(screen.getByText(/Create or join a workspace/i)).toBeInTheDocument()

    useWorkspaceStore.setState({ activeWorkspaceId: 'ws-1' })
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
    vi.mocked(healthApi.fetchSystemHealth).mockResolvedValue({
      success: true,
      message: 'ok',
      timestamp: now,
      data: {
        status: 'UP',
        service: 'teamflow-backend',
        version: '1.0.0',
        activeProfile: 'dev',
        timestamp: now,
        database: { status: 'UP', product: 'PostgreSQL', flywaySchemaVersion: 'V6' },
      },
    })
    vi.mocked(dashboardApi.getDashboardSummaryApi).mockResolvedValue({
      activeProjects: 1,
      totalTasks: 8,
      assignedToMe: 3,
      completedTasks: 5,
      overdueTasks: 1,
      projects: [
        {
          id: 'p-1',
          workspaceId: 'ws-1',
          projectKey: 'CORE',
          name: 'Core Platform',
          description: 'Core',
          status: 'ACTIVE',
          priority: 'HIGH',
          leadId: 'u-1',
          leadName: 'Alex Rivera',
          startDate: null,
          dueDate: '2026-12-31',
          archivedAt: null,
          createdById: 'u-1',
          createdByName: 'Alex Rivera',
          totalTasks: 8,
          completedTasks: 5,
          version: 0,
          createdAt: now,
          updatedAt: now,
        },
      ],
      upcomingDeadlines: [
        {
          id: 't-1',
          workspaceId: 'ws-1',
          projectId: 'p-1',
          projectKey: 'CORE',
          projectName: 'Core Platform',
          taskKey: 'CORE-5',
          title: 'Deploy Flyway V6 cleanly',
          description: null,
          status: 'IN_PROGRESS',
          priority: 'URGENT',
          creatorId: 'u-1',
          creatorName: 'Alex Rivera',
          assigneeId: 'u-1',
          assigneeName: 'Alex Rivera',
          assigneeEmail: 'alex@teamflow.local',
          dueDate: '2026-12-20',
          overdue: false,
          estimatedMinutes: 30,
          position: 0,
          completedAt: null,
          labels: [],
          subtaskCount: 1,
          completedSubtaskCount: 0,
          version: 0,
          createdAt: now,
          updatedAt: now,
        },
      ],
      recentlyUpdatedTasks: [],
    })

    rerender(
      <QueryClientProvider client={qc}>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText(/Deploy Flyway V6 cleanly/i)).toBeInTheDocument()
    expect(screen.getAllByText(/Core Platform/i).length).toBeGreaterThan(0)
  })
})
