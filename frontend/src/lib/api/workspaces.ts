import { apiClient } from '@/lib/api/client'
import type {
  ApiResponse,
  InvitationPreview,
  Workspace,
  WorkspaceAuditLog,
  WorkspaceInvitation,
  WorkspaceMember,
  WorkspaceRole,
} from '@/types/api'

export async function listWorkspacesApi(): Promise<Workspace[]> {
  const res = await apiClient.get<ApiResponse<Workspace[]>>('/workspaces')
  return res.data.data
}

export async function getWorkspaceApi(workspaceId: string): Promise<Workspace> {
  const res = await apiClient.get<ApiResponse<Workspace>>(`/workspaces/${workspaceId}`)
  return res.data.data
}

export async function createWorkspaceApi(payload: {
  name: string
  description?: string
}): Promise<Workspace> {
  const res = await apiClient.post<ApiResponse<Workspace>>('/workspaces', payload)
  return res.data.data
}

export async function updateWorkspaceApi(
  workspaceId: string,
  payload: {
    name: string
    description?: string
    defaultMemberRole: WorkspaceRole
    allowMemberInvites: boolean
  },
): Promise<Workspace> {
  const res = await apiClient.patch<ApiResponse<Workspace>>(`/workspaces/${workspaceId}`, payload)
  return res.data.data
}

export async function deleteWorkspaceApi(workspaceId: string): Promise<void> {
  await apiClient.delete(`/workspaces/${workspaceId}`)
}

export async function leaveWorkspaceApi(workspaceId: string): Promise<void> {
  await apiClient.post(`/workspaces/${workspaceId}/leave`)
}

export async function listMembersApi(workspaceId: string): Promise<WorkspaceMember[]> {
  const res = await apiClient.get<ApiResponse<WorkspaceMember[]>>(
    `/workspaces/${workspaceId}/members`,
  )
  return res.data.data
}

export async function updateMemberRoleApi(
  workspaceId: string,
  memberId: string,
  role: WorkspaceRole,
): Promise<WorkspaceMember> {
  const res = await apiClient.patch<ApiResponse<WorkspaceMember>>(
    `/workspaces/${workspaceId}/members/${memberId}/role`,
    { role },
  )
  return res.data.data
}

export async function removeMemberApi(workspaceId: string, memberId: string): Promise<void> {
  await apiClient.delete(`/workspaces/${workspaceId}/members/${memberId}`)
}

export async function transferOwnershipApi(
  workspaceId: string,
  targetMemberId: string,
): Promise<Workspace> {
  const res = await apiClient.post<ApiResponse<Workspace>>(
    `/workspaces/${workspaceId}/transfer-ownership`,
    { targetMemberId },
  )
  return res.data.data
}

export async function listWorkspaceAuditLogsApi(workspaceId: string): Promise<WorkspaceAuditLog[]> {
  const res = await apiClient.get<ApiResponse<WorkspaceAuditLog[]>>(
    `/workspaces/${workspaceId}/audit-logs`,
  )
  return res.data.data
}

export async function inviteMemberApi(
  workspaceId: string,
  payload: { email: string; role: WorkspaceRole },
): Promise<WorkspaceInvitation> {
  const res = await apiClient.post<ApiResponse<WorkspaceInvitation>>(
    `/workspaces/${workspaceId}/invitations`,
    payload,
  )
  return res.data.data
}

export async function listWorkspaceInvitationsApi(
  workspaceId: string,
): Promise<WorkspaceInvitation[]> {
  const res = await apiClient.get<ApiResponse<WorkspaceInvitation[]>>(
    `/workspaces/${workspaceId}/invitations`,
  )
  return res.data.data
}

export async function resendInvitationApi(
  workspaceId: string,
  invitationId: string,
): Promise<WorkspaceInvitation> {
  const res = await apiClient.post<ApiResponse<WorkspaceInvitation>>(
    `/workspaces/${workspaceId}/invitations/${invitationId}/resend`,
  )
  return res.data.data
}

export async function revokeInvitationApi(
  workspaceId: string,
  invitationId: string,
): Promise<void> {
  await apiClient.delete(`/workspaces/${workspaceId}/invitations/${invitationId}`)
}

export async function listMyInvitationsApi(): Promise<WorkspaceInvitation[]> {
  const res = await apiClient.get<ApiResponse<WorkspaceInvitation[]>>('/invitations/me')
  return res.data.data
}

export async function previewInvitationApi(token: string): Promise<InvitationPreview> {
  const res = await apiClient.get<ApiResponse<InvitationPreview>>(
    `/invitations/${encodeURIComponent(token)}`,
  )
  return res.data.data
}

export async function acceptInvitationByTokenApi(token: string): Promise<Workspace> {
  const res = await apiClient.post<ApiResponse<Workspace>>(
    `/invitations/${encodeURIComponent(token)}/accept`,
  )
  return res.data.data
}

export async function declineInvitationByTokenApi(token: string): Promise<void> {
  await apiClient.post(`/invitations/${encodeURIComponent(token)}/decline`)
}

export async function acceptInvitationByIdApi(invitationId: string): Promise<Workspace> {
  const res = await apiClient.post<ApiResponse<Workspace>>(`/invitations/id/${invitationId}/accept`)
  return res.data.data
}

export async function declineInvitationByIdApi(invitationId: string): Promise<void> {
  await apiClient.post(`/invitations/id/${invitationId}/decline`)
}
