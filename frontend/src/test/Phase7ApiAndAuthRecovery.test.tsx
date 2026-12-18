import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import axios, { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from '@/features/auth/authStore'
import { ForgotPasswordPage } from '@/features/auth/ForgotPasswordPage'
import { ProtectedRoute } from '@/features/auth/ProtectedRoute'
import { ResetPasswordPage } from '@/features/auth/ResetPasswordPage'
import { VerifyEmailPage } from '@/features/auth/VerifyEmailPage'
import * as authApi from '@/lib/api/auth'
import { apiClient, extractApiErrorMessage, performSilentRefresh } from '@/lib/api/client'
import * as collabApi from '@/lib/api/collaboration'
import * as dashboardApi from '@/lib/api/dashboard'
import * as healthApi from '@/lib/api/health'
import * as projectsApi from '@/lib/api/projects'
import * as tasksApi from '@/lib/api/tasks'
import * as workspacesApi from '@/lib/api/workspaces'

function wrap(ui: React.ReactNode, initialEntry = '/') {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <Routes>
          <Route path="/login" element={<div>Login Screen</div>} />
          <Route path="*" element={ui} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('Phase 7 API Client, Service Contracts & Auth Recovery Coverage', () => {
  const originalAdapter = apiClient.defaults.adapter
  const originalGlobalAdapter = axios.defaults.adapter

  const sampleUser = {
    id: 'u-1',
    email: 'alex@teamflow.local',
    fullName: 'Alex Rivera',
    emailVerified: false,
    active: true,
    timezone: 'UTC',
    createdAt: '2026-12-01T00:00:00Z',
    updatedAt: '2026-12-01T00:00:00Z',
  }

  beforeEach(() => {
    vi.restoreAllMocks()
    useAuthStore.setState({ accessToken: 'tok-init', user: sampleUser, isInitialized: true })
  })

  afterEach(() => {
    apiClient.defaults.adapter = originalAdapter
    axios.defaults.adapter = originalGlobalAdapter
    vi.restoreAllMocks()
  })

  it('attaches Bearer token, handles 401 silent refresh retry, and cleans errors', async () => {
    let protectedAttempts = 0
    const mockAdapter = async (config: InternalAxiosRequestConfig) => {
      if (config.url?.includes('/auth/refresh')) {
        return {
          data: {
            success: true,
            message: 'ok',
            data: {
              accessToken: 'tok-refreshed',
              tokenType: 'Bearer',
              expiresInSeconds: 900,
              user: sampleUser,
            },
          },
          status: 200,
          statusText: 'OK',
          headers: {},
          config,
        }
      }
      if (config.url?.includes('/protected-ping')) {
        protectedAttempts += 1
        if (protectedAttempts === 1) {
          throw new AxiosError(
            'Unauthorized',
            'ERR_BAD_REQUEST',
            config,
            {},
            {
              data: { message: 'Access expired' },
              status: 401,
              statusText: 'Unauthorized',
              headers: {},
              config,
            },
          )
        }
        expect(config.headers?.Authorization).toBe('Bearer tok-refreshed')
        return {
          data: { success: true, data: 'pong' },
          status: 200,
          statusText: 'OK',
          headers: {},
          config,
        }
      }
      throw new AxiosError(
        'Login failed',
        'ERR_BAD_REQUEST',
        config,
        {},
        {
          data: { message: 'Invalid login' },
          status: 401,
          statusText: 'Unauthorized',
          headers: {},
          config,
        },
      )
    }
    apiClient.defaults.adapter = mockAdapter
    axios.defaults.adapter = mockAdapter

    const res = await apiClient.get('/protected-ping')
    expect(res.data.data).toBe('pong')
    expect(protectedAttempts).toBe(2)
    expect(useAuthStore.getState().accessToken).toBe('tok-refreshed')

    // Login path 401 must skip silent refresh
    await expect(apiClient.post('/auth/login', {})).rejects.toThrow()

    // Failed performSilentRefresh clears auth store
    const failingAdapter = async (config: InternalAxiosRequestConfig) => {
      throw new AxiosError('Fail', 'ERR_BAD_REQUEST', config)
    }
    apiClient.defaults.adapter = failingAdapter
    axios.defaults.adapter = failingAdapter
    const nilToken = await performSilentRefresh()
    expect(nilToken).toBeNull()
    expect(useAuthStore.getState().accessToken).toBeNull()

    const axiosErr = new AxiosError(
      'Request failed',
      'ERR_BAD_REQUEST',
      undefined,
      {},
      {
        data: { message: 'Bad input' },
        status: 400,
        statusText: 'Bad Request',
        headers: {},
        config: { headers: new AxiosHeaders() },
      },
    )
    expect(extractApiErrorMessage(axiosErr, 'fallback')).toBe('Bad input')
    expect(extractApiErrorMessage(new Error('Network down'), 'fallback')).toBe('Network down')
    expect(extractApiErrorMessage('unknown', 'fallback')).toBe('fallback')
  })

  it('exercises auth, workspace, project, task, dashboard, health & collaboration API modules', async () => {
    const okEnvelope = (data: unknown) => ({ data: { success: true, message: 'ok', data } })
    const getSpy = vi
      .spyOn(apiClient, 'get')
      .mockResolvedValue(okEnvelope({ id: 'x-1', unreadCount: 3, items: [] }))
    const postSpy = vi
      .spyOn(apiClient, 'post')
      .mockResolvedValue(okEnvelope({ id: 'x-1', unreadCount: 3, markedRead: 2 }))
    const patchSpy = vi.spyOn(apiClient, 'patch').mockResolvedValue(okEnvelope({ id: 'x-1' }))
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue(okEnvelope([]))
    const delSpy = vi.spyOn(apiClient, 'delete').mockResolvedValue(okEnvelope(null))

    await healthApi.fetchSystemHealth()
    await dashboardApi.getDashboardSummaryApi('ws-1')

    await authApi.registerApi({ fullName: 'A', email: 'a@tf.dev', password: 'Password1' })
    await authApi.loginApi({ email: 'a@tf.dev', password: 'Password1' })
    await authApi.logoutApi()
    await authApi.verifyEmailApi('tok')
    await authApi.resendVerificationApi('a@tf.dev')
    await authApi.forgotPasswordApi('a@tf.dev')
    await authApi.resetPasswordApi({ token: 'tok', newPassword: 'Password2' })
    await authApi.listSessionsApi()
    await authApi.revokeSessionApi('s-1')
    await authApi.getCurrentUserApi()
    await authApi.updateProfileApi({ fullName: 'A', timezone: 'UTC' })
    await authApi.changePasswordApi({ currentPassword: 'Password1', newPassword: 'Password2' })

    await workspacesApi.listWorkspacesApi()
    await workspacesApi.getWorkspaceApi('ws-1')
    await workspacesApi.createWorkspaceApi({ name: 'Eng', description: 'Core' })
    await workspacesApi.updateWorkspaceApi('ws-1', {
      name: 'Eng',
      defaultMemberRole: 'MEMBER',
      allowMemberInvites: true,
    })
    await workspacesApi.deleteWorkspaceApi('ws-1')
    await workspacesApi.leaveWorkspaceApi('ws-1')
    await workspacesApi.listMembersApi('ws-1')
    await workspacesApi.updateMemberRoleApi('ws-1', 'm-1', 'ADMIN')
    await workspacesApi.removeMemberApi('ws-1', 'm-1')
    await workspacesApi.transferOwnershipApi('ws-1', 'm-1')
    await workspacesApi.listWorkspaceAuditLogsApi('ws-1')
    await workspacesApi.inviteMemberApi('ws-1', { email: 'b@tf.dev', role: 'MEMBER' })
    await workspacesApi.listWorkspaceInvitationsApi('ws-1')
    await workspacesApi.resendInvitationApi('ws-1', 'i-1')
    await workspacesApi.revokeInvitationApi('ws-1', 'i-1')
    await workspacesApi.listMyInvitationsApi()
    await workspacesApi.previewInvitationApi('tok/1')
    await workspacesApi.acceptInvitationByTokenApi('tok/1')
    await workspacesApi.declineInvitationByTokenApi('tok/1')
    await workspacesApi.acceptInvitationByIdApi('i-1')
    await workspacesApi.declineInvitationByIdApi('i-1')

    await projectsApi.listProjectsApi('ws-1', true)
    await projectsApi.getProjectApi('ws-1', 'p-1')
    await projectsApi.createProjectApi('ws-1', { name: 'Core', projectKey: 'COR' })
    await projectsApi.updateProjectApi('ws-1', 'p-1', {
      name: 'Core',
      status: 'ACTIVE',
      priority: 'HIGH',
    })
    await projectsApi.archiveProjectApi('ws-1', 'p-1')
    await projectsApi.restoreProjectApi('ws-1', 'p-1')
    await projectsApi.deleteProjectApi('ws-1', 'p-1')
    await projectsApi.listProjectMembersApi('ws-1', 'p-1')
    await projectsApi.addProjectMemberApi('ws-1', 'p-1', 'u-2')
    await projectsApi.removeProjectMemberApi('ws-1', 'p-1', 'u-2')

    await tasksApi.listProjectTasksApi('p-1', {
      search: 'bug',
      status: 'TODO',
      priority: 'HIGH',
      unassignedOnly: true,
      dueFrom: '2026-01-01',
      dueTo: '2026-12-31',
      labelIds: ['l-1'],
    })
    await tasksApi.listWorkspaceTasksApi('ws-1', { projectId: 'p-1', assigneeId: 'u-1' })
    await tasksApi.listAssignedToMeApi({ workspaceId: 'ws-1' })
    await tasksApi.getTaskApi('t-1')
    await tasksApi.createTaskApi('p-1', { title: 'Task 1' })
    await tasksApi.updateTaskApi('t-1', { title: 'Task 1', status: 'DONE', priority: 'URGENT' })
    await tasksApi.updateTaskStatusApi('t-1', 'IN_PROGRESS')
    await tasksApi.moveTaskApi('t-1', { targetStatus: 'IN_REVIEW', targetIndex: 0 })
    await tasksApi.updateTaskAssigneeApi('t-1', 'u-2')
    await tasksApi.deleteTaskApi('t-1')
    await tasksApi.attachLabelApi('t-1', 'l-1')
    await tasksApi.detachLabelApi('t-1', 'l-1')
    await tasksApi.listWorkspaceLabelsApi('ws-1')
    await tasksApi.createLabelApi('ws-1', { name: 'Bug', color: '#ef4444' })
    await tasksApi.deleteLabelApi('ws-1', 'l-1')
    await tasksApi.listSubtasksApi('t-1')
    await tasksApi.createSubtaskApi('t-1', 'Check')
    await tasksApi.updateSubtaskApi('t-1', 's-1', { completed: true })
    await tasksApi.reorderSubtasksApi('t-1', ['s-1'])
    await tasksApi.deleteSubtaskApi('t-1', 's-1')

    await collabApi.listCommentsApi('t-1')
    await collabApi.createCommentApi('t-1', { body: 'Hi' })
    await collabApi.updateCommentApi('c-1', { body: 'Edited' })
    await collabApi.deleteCommentApi('c-1')
    await collabApi.listWatchersApi('t-1')
    await collabApi.followTaskApi('t-1')
    await collabApi.unfollowTaskApi('t-1')
    await collabApi.listNotificationsApi({ unreadOnly: true, type: 'USER_MENTIONED' })
    expect(await collabApi.getUnreadNotificationCountApi()).toBe(3)
    await collabApi.markNotificationReadApi('n-1')
    expect(await collabApi.markAllNotificationsReadApi()).toBe(2)
    await collabApi.deleteNotificationApi('n-1')
    await collabApi.getNotificationPreferencesApi()
    await collabApi.updateNotificationPreferencesApi({ mentions: false })
    await collabApi.listWorkspaceActivityApi('ws-1', { actionType: 'TASK_CREATED' })
    await collabApi.listProjectActivityApi('p-1', { actionType: 'TASK_CREATED' })
    await collabApi.listTaskActivityApi('t-1', { actionType: 'TASK_CREATED' })
    await collabApi.listProjectMilestonesApi('p-1')
    await collabApi.createMilestoneApi('p-1', { title: 'GA', targetDate: '2026-12-31' })
    await collabApi.updateMilestoneApi('m-1', { completed: true })
    await collabApi.deleteMilestoneApi('m-1')
    await collabApi.getWorkspaceCalendarApi('ws-1', {
      from: '2026-12-01',
      to: '2026-12-31',
      projectId: 'p-1',
      assigneeId: 'u-1',
      status: 'TODO',
      priority: 'HIGH',
    })
    await collabApi.updateTaskDueDateApi('t-1', '2026-12-31')
    await collabApi.getAnalyticsOverviewApi('ws-1', {
      from: '2026-12-01',
      to: '2026-12-31',
      projectId: 'p-1',
      assigneeId: 'u-1',
      status: 'TODO',
      priority: 'HIGH',
      includeArchived: true,
    })
    await collabApi.downloadTaskReportCsvApi('ws-1', { reportType: 'OVERDUE' })
    await collabApi.downloadWorkloadReportCsvApi('ws-1', {})

    expect(getSpy).toHaveBeenCalled()
    expect(postSpy).toHaveBeenCalled()
    expect(patchSpy).toHaveBeenCalled()
    expect(putSpy).toHaveBeenCalled()
    expect(delSpy).toHaveBeenCalled()
  })

  it('renders ForgotPasswordPage, ResetPasswordPage, VerifyEmailPage and ProtectedRoute transitions', async () => {
    // ProtectedRoute loading state & redirect state
    useAuthStore.setState({ accessToken: null, user: null, isInitialized: false })
    const { rerender } = wrap(
      <Routes>
        <Route path="/login" element={<div>Login Screen</div>} />
        <Route element={<ProtectedRoute />}>
          <Route path="/secret" element={<div>Secret Workspace</div>} />
        </Route>
      </Routes>,
      '/secret',
    )
    expect(screen.getByText(/Restoring secure session/i)).toBeInTheDocument()

    useAuthStore.setState({ accessToken: null, user: null, isInitialized: true })
    rerender(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter initialEntries={['/secret']}>
          <Routes>
            <Route path="/login" element={<div>Login Screen</div>} />
            <Route element={<ProtectedRoute />}>
              <Route path="/secret" element={<div>Secret Workspace</div>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(screen.getByText('Login Screen')).toBeInTheDocument()

    // ForgotPasswordPage submit + confirmation
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { success: true, message: 'ok', data: null },
      status: 200,
      statusText: 'OK',
      headers: new AxiosHeaders(),
      config: { headers: new AxiosHeaders() },
    })

    wrap(<ForgotPasswordPage />)
    fireEvent.change(screen.getByLabelText(/Account Email/i), {
      target: { value: 'alex@teamflow.local' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Send Reset Link/i }))
    await waitFor(() =>
      expect(screen.getByText(/password reset link has been sent/i)).toBeInTheDocument(),
    )

    // ResetPasswordPage submit -> redirects to login
    wrap(<ResetPasswordPage />, '/reset-password?token=reset-token-999')
    fireEvent.change(screen.getByLabelText(/^New Password$/i), { target: { value: 'StrongPass9' } })
    fireEvent.change(screen.getByLabelText(/Confirm New Password/i), {
      target: { value: 'StrongPass9' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Reset Password/i }))
    await waitFor(() => expect(screen.getByText('Login Screen')).toBeInTheDocument())

    // VerifyEmailPage with query token updates auth store
    useAuthStore.setState({ accessToken: 'tok-init', user: sampleUser, isInitialized: true })
    wrap(<VerifyEmailPage />, '/verify-email?token=placeholder')
    await waitFor(() => expect(screen.getByText(/verified successfully/i)).toBeInTheDocument())
    expect(useAuthStore.getState().user?.emailVerified).toBe(true)
    expect(postSpy).toHaveBeenCalled()
  })
})
