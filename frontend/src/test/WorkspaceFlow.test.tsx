import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { WorkspaceSwitcher } from '@/features/workspaces/WorkspaceSwitcher'
import { TeamMembersPage } from '@/features/workspaces/TeamMembersPage'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { useAuthStore } from '@/features/auth/authStore'
import * as workspaceApi from '@/lib/api/workspaces'

function renderWithProviders(ui: React.ReactElement) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Phase 3 Workspace Switcher & Permission-Aware UI', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    window.localStorage.clear()
    useWorkspaceStore.setState({ activeWorkspaceId: null })
    useAuthStore.setState({
      accessToken: 'jwt',
      isInitialized: true,
      user: {
        id: 'u-1',
        email: 'viewer@teamflow.dev',
        fullName: 'Vera Viewer',
        emailVerified: true,
        active: true,
        createdAt: '2026-12-14T00:00:00Z',
        updatedAt: '2026-12-14T00:00:00Z',
      },
    })
  })

  it('switches active workspace in WorkspaceSwitcher', async () => {
    vi.spyOn(workspaceApi, 'listWorkspacesApi').mockResolvedValue([
      {
        id: 'ws-1',
        name: 'Alpha Space',
        slug: 'alpha-space',
        description: null,
        ownerId: 'u-1',
        ownerName: 'Vera Viewer',
        currentUserRole: 'OWNER',
        defaultMemberRole: 'MEMBER',
        allowMemberInvites: false,
        memberCount: 2,
        version: 0,
        createdAt: '2026-12-14T00:00:00Z',
        updatedAt: '2026-12-14T00:00:00Z',
      },
      {
        id: 'ws-2',
        name: 'Beta Space',
        slug: 'beta-space',
        description: null,
        ownerId: 'u-2',
        ownerName: 'Other Owner',
        currentUserRole: 'VIEWER',
        defaultMemberRole: 'MEMBER',
        allowMemberInvites: false,
        memberCount: 5,
        version: 0,
        createdAt: '2026-12-14T00:00:00Z',
        updatedAt: '2026-12-14T00:00:00Z',
      },
    ])

    renderWithProviders(<WorkspaceSwitcher />)

    await waitFor(() => {
      expect(screen.getByText('Alpha Space')).toBeInTheDocument()
    })

    fireEvent.click(screen.getByRole('button', { name: /Alpha Space/i }))
    fireEvent.click(screen.getByText('Beta Space'))

    expect(useWorkspaceStore.getState().activeWorkspaceId).toBe('ws-2')
  })

  it('hides Invite Member and Transfer Owner controls for VIEWER role', async () => {
    useWorkspaceStore.setState({ activeWorkspaceId: 'ws-2' })

    vi.spyOn(workspaceApi, 'getWorkspaceApi').mockResolvedValue({
      id: 'ws-2',
      name: 'Beta Space',
      slug: 'beta-space',
      description: null,
      ownerId: 'u-2',
      ownerName: 'Other Owner',
      currentUserRole: 'VIEWER',
      defaultMemberRole: 'MEMBER',
      allowMemberInvites: false,
      memberCount: 2,
      version: 0,
      createdAt: '2026-12-14T00:00:00Z',
      updatedAt: '2026-12-14T00:00:00Z',
    })

    vi.spyOn(workspaceApi, 'listMembersApi').mockResolvedValue([
      {
        id: 'm-1',
        userId: 'u-2',
        email: 'owner@teamflow.dev',
        fullName: 'Other Owner',
        avatarUrl: null,
        role: 'OWNER',
        joinedAt: '2026-12-14T00:00:00Z',
      },
      {
        id: 'm-2',
        userId: 'u-1',
        email: 'viewer@teamflow.dev',
        fullName: 'Vera Viewer',
        avatarUrl: null,
        role: 'VIEWER',
        joinedAt: '2026-12-14T00:00:00Z',
      },
    ])

    renderWithProviders(<TeamMembersPage />)

    await waitFor(() => {
      expect(screen.getByText('Other Owner')).toBeInTheDocument()
    })

    expect(screen.queryByRole('button', { name: /Invite Member/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Transfer Owner/i })).not.toBeInTheDocument()
  })
})
