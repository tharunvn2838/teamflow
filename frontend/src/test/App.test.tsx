import { render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from '@/App'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import * as healthApi from '@/lib/api/health'
import * as workspaceApi from '@/lib/api/workspaces'
import * as collaborationApi from '@/lib/api/collaboration'

describe('App Phase 2-5 Shell & Auth Foundation', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    window.history.pushState({}, '', '/')
    useWorkspaceStore.setState({ activeWorkspaceId: null })
  })

  it('redirects unauthenticated users to /login when no session exists', async () => {
    useAuthStore.setState({
      accessToken: null,
      user: null,
      isInitialized: true,
    })

    render(<App />)

    await waitFor(() => {
      expect(screen.getByText('Sign in to TeamFlow')).toBeInTheDocument()
    })
  })

  it('renders AppShell, personalized Dashboard, and live health footer when authenticated', async () => {
    useAuthStore.setState({
      accessToken: 'in-memory-jwt',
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

    vi.spyOn(workspaceApi, 'listWorkspacesApi').mockResolvedValue([])
    vi.spyOn(collaborationApi, 'getUnreadNotificationCountApi').mockResolvedValue(2)
    vi.spyOn(healthApi, 'fetchSystemHealth').mockResolvedValue({
      success: true,
      message: 'TeamFlow backend is operational',
      timestamp: '2026-12-14T16:20:00Z',
      correlationId: 'test-corr-id',
      data: {
        status: 'UP',
        service: 'teamflow-backend',
        version: '1.0.0',
        activeProfile: 'dev',
        timestamp: '2026-12-14T16:20:00Z',
        database: {
          status: 'UP',
          product: 'PostgreSQL',
          version: '16.14',
          flywaySchemaVersion: '5',
        },
      },
    })

    render(<App />)

    expect(await screen.findByText('TeamFlow')).toBeInTheDocument()
    expect(screen.getAllByText('Alice Mercer').length).toBeGreaterThanOrEqual(1)

    await waitFor(() => {
      expect(screen.getByText(/teamflow-backend/i)).toBeInTheDocument()
    })
    expect(screen.getByText(/Flyway v5/i)).toBeInTheDocument()
  })
})
