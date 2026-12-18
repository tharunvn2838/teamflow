import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ProjectsPage } from '@/features/projects/ProjectsPage'
import { ProjectDetailPage } from '@/features/projects/ProjectDetailPage'
import { TaskFormDialog } from '@/features/tasks/TaskFormDialog'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import * as workspaceApi from '@/lib/api/workspaces'
import * as projectApi from '@/lib/api/projects'
import * as taskApi from '@/lib/api/tasks'

function renderWithQuery(ui: React.ReactElement) {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(<QueryClientProvider client={qc}>{ui}</QueryClientProvider>)
}

describe('Phase 4 Projects & Tasks UI', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    useWorkspaceStore.setState({ activeWorkspaceId: 'ws-1' })
  })

  it('renders ProjectsPage with progress and hides New Project button for MEMBER', async () => {
    vi.spyOn(workspaceApi, 'getWorkspaceApi').mockResolvedValue({
      id: 'ws-1',
      name: 'Core WS',
      slug: 'core-ws',
      description: null,
      ownerId: 'u-1',
      ownerName: 'Owner',
      currentUserRole: 'MEMBER',
      defaultMemberRole: 'MEMBER',
      allowMemberInvites: false,
      memberCount: 2,
      version: 0,
      createdAt: '2026-12-14T00:00:00Z',
      updatedAt: '2026-12-14T00:00:00Z',
    })
    vi.spyOn(workspaceApi, 'listMembersApi').mockResolvedValue([])
    vi.spyOn(projectApi, 'listProjectsApi').mockResolvedValue([
      {
        id: 'p-1',
        workspaceId: 'ws-1',
        projectKey: 'CORE',
        name: 'Core Platform',
        description: 'Backend API',
        status: 'ACTIVE',
        priority: 'HIGH',
        leadId: 'u-1',
        leadName: 'Owner',
        startDate: null,
        dueDate: '2026-12-31',
        archivedAt: null,
        createdById: 'u-1',
        createdByName: 'Owner',
        totalTasks: 4,
        completedTasks: 2,
        version: 0,
        createdAt: '2026-12-14T00:00:00Z',
        updatedAt: '2026-12-14T00:00:00Z',
      },
    ])

    renderWithQuery(
      <MemoryRouter>
        <ProjectsPage />
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText('Core Platform')).toBeInTheDocument()
    })
    expect(screen.getByText('2/4 tasks done')).toBeInTheDocument()
    expect(screen.getByText('50%')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /New Project/i })).not.toBeInTheDocument()
  })

  it('validates TaskFormDialog and submits task creation', async () => {
    const createSpy = vi.spyOn(taskApi, 'createTaskApi').mockResolvedValue({
      id: 't-1',
      workspaceId: 'ws-1',
      projectId: 'p-1',
      projectName: 'Core Platform',
      projectKey: 'CORE',
      taskKey: 'CORE-1',
      title: 'Build search bar',
      description: null,
      status: 'TODO',
      priority: 'HIGH',
      creatorId: 'u-1',
      creatorName: 'Owner',
      assigneeId: null,
      assigneeName: null,
      assigneeEmail: null,
      dueDate: null,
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
    })

    const onOpenChange = vi.fn()
    renderWithQuery(
      <TaskFormDialog
        open={true}
        onOpenChange={onOpenChange}
        projectId="p-1"
        members={[]}
        labels={[]}
      />,
    )

    fireEvent.click(screen.getByRole('button', { name: /Create Task/i }))
    await waitFor(() => {
      expect(screen.getByText('Task title must be at least 2 characters')).toBeInTheDocument()
    })

    fireEvent.input(screen.getByLabelText('Title'), {
      target: { value: 'Build search bar' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Create Task/i }))

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith(
        'p-1',
        expect.objectContaining({ title: 'Build search bar' }),
      )
    })
  })

  it('passes search and status filter parameters on ProjectDetailPage', async () => {
    vi.spyOn(workspaceApi, 'getWorkspaceApi').mockResolvedValue({
      id: 'ws-1',
      name: 'Core WS',
      slug: 'core-ws',
      description: null,
      ownerId: 'u-1',
      ownerName: 'Owner',
      currentUserRole: 'OWNER',
      defaultMemberRole: 'MEMBER',
      allowMemberInvites: false,
      memberCount: 1,
      version: 0,
      createdAt: '2026-12-14T00:00:00Z',
      updatedAt: '2026-12-14T00:00:00Z',
    })
    vi.spyOn(projectApi, 'getProjectApi').mockResolvedValue({
      id: 'p-1',
      workspaceId: 'ws-1',
      projectKey: 'CORE',
      name: 'Core Platform',
      description: null,
      status: 'ACTIVE',
      priority: 'HIGH',
      leadId: 'u-1',
      leadName: 'Owner',
      startDate: null,
      dueDate: null,
      archivedAt: null,
      createdById: 'u-1',
      createdByName: 'Owner',
      totalTasks: 1,
      completedTasks: 0,
      version: 0,
      createdAt: '2026-12-14T00:00:00Z',
      updatedAt: '2026-12-14T00:00:00Z',
    })
    vi.spyOn(workspaceApi, 'listMembersApi').mockResolvedValue([])
    vi.spyOn(projectApi, 'listProjectMembersApi').mockResolvedValue([])
    vi.spyOn(taskApi, 'listWorkspaceLabelsApi').mockResolvedValue([])
    const listTasksSpy = vi.spyOn(taskApi, 'listProjectTasksApi').mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    })

    renderWithQuery(
      <MemoryRouter initialEntries={['/projects/p-1']}>
        <Routes>
          <Route path="/projects/:projectId" element={<ProjectDetailPage />} />
        </Routes>
      </MemoryRouter>,
    )

    await screen.findByText('Core Platform')
    fireEvent.click(screen.getByRole('tab', { name: /List/i }))

    await waitFor(() => {
      expect(listTasksSpy).toHaveBeenCalled()
    })

    fireEvent.input(
      await screen.findByPlaceholderText(/Search by task key, title, or description/i),
      { target: { value: 'CORE-1' } },
    )
    fireEvent.change(screen.getByLabelText('Filter by status'), {
      target: { value: 'IN_PROGRESS' },
    })

    await waitFor(() => {
      expect(listTasksSpy).toHaveBeenLastCalledWith(
        'p-1',
        expect.objectContaining({
          search: 'CORE-1',
          status: 'IN_PROGRESS',
          page: 0,
        }),
      )
    })
  })
})
