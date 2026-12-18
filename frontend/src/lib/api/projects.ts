import { apiClient } from '@/lib/api/client'
import type { ApiResponse, Project, ProjectMember, ProjectStatus, TaskPriority } from '@/types/api'

export async function listProjectsApi(
  workspaceId: string,
  includeArchived = false,
): Promise<Project[]> {
  const res = await apiClient.get<ApiResponse<Project[]>>(`/workspaces/${workspaceId}/projects`, {
    params: { includeArchived },
  })
  return res.data.data
}

export async function getProjectApi(workspaceId: string, projectId: string): Promise<Project> {
  const res = await apiClient.get<ApiResponse<Project>>(
    `/workspaces/${workspaceId}/projects/${projectId}`,
  )
  return res.data.data
}

export async function createProjectApi(
  workspaceId: string,
  payload: {
    name: string
    projectKey: string
    description?: string
    status?: ProjectStatus
    priority?: TaskPriority
    leadId?: string | null
    startDate?: string | null
    dueDate?: string | null
  },
): Promise<Project> {
  const res = await apiClient.post<ApiResponse<Project>>(
    `/workspaces/${workspaceId}/projects`,
    payload,
  )
  return res.data.data
}

export async function updateProjectApi(
  workspaceId: string,
  projectId: string,
  payload: {
    name: string
    description?: string
    status: ProjectStatus
    priority: TaskPriority
    leadId?: string | null
    startDate?: string | null
    dueDate?: string | null
  },
): Promise<Project> {
  const res = await apiClient.patch<ApiResponse<Project>>(
    `/workspaces/${workspaceId}/projects/${projectId}`,
    payload,
  )
  return res.data.data
}

export async function archiveProjectApi(workspaceId: string, projectId: string): Promise<Project> {
  const res = await apiClient.post<ApiResponse<Project>>(
    `/workspaces/${workspaceId}/projects/${projectId}/archive`,
  )
  return res.data.data
}

export async function restoreProjectApi(workspaceId: string, projectId: string): Promise<Project> {
  const res = await apiClient.post<ApiResponse<Project>>(
    `/workspaces/${workspaceId}/projects/${projectId}/restore`,
  )
  return res.data.data
}

export async function deleteProjectApi(workspaceId: string, projectId: string): Promise<void> {
  await apiClient.delete(`/workspaces/${workspaceId}/projects/${projectId}`)
}

export async function listProjectMembersApi(
  workspaceId: string,
  projectId: string,
): Promise<ProjectMember[]> {
  const res = await apiClient.get<ApiResponse<ProjectMember[]>>(
    `/workspaces/${workspaceId}/projects/${projectId}/members`,
  )
  return res.data.data
}

export async function addProjectMemberApi(
  workspaceId: string,
  projectId: string,
  userId: string,
): Promise<ProjectMember> {
  const res = await apiClient.post<ApiResponse<ProjectMember>>(
    `/workspaces/${workspaceId}/projects/${projectId}/members`,
    { userId },
  )
  return res.data.data
}

export async function removeProjectMemberApi(
  workspaceId: string,
  projectId: string,
  userId: string,
): Promise<void> {
  await apiClient.delete(`/workspaces/${workspaceId}/projects/${projectId}/members/${userId}`)
}
