import { apiClient } from '@/lib/api/client'
import type {
  ApiResponse,
  Label,
  PageResponse,
  Subtask,
  TaskItem,
  TaskPriority,
  TaskStatus,
} from '@/types/api'

export interface TaskQueryParams {
  search?: string
  status?: TaskStatus | ''
  priority?: TaskPriority | ''
  assigneeId?: string
  unassignedOnly?: boolean
  dueFrom?: string
  dueTo?: string
  labelIds?: string[]
  page?: number
  size?: number
  sortBy?: string
  sortDir?: 'asc' | 'desc'
}

function cleanParams(params: TaskQueryParams): Record<string, unknown> {
  const out: Record<string, unknown> = {
    page: params.page ?? 0,
    size: params.size ?? 20,
    sortBy: params.sortBy ?? 'createdAt',
    sortDir: params.sortDir ?? 'desc',
  }
  if (params.search && params.search.trim()) out.search = params.search.trim()
  if (params.status) out.status = params.status
  if (params.priority) out.priority = params.priority
  if (params.unassignedOnly) {
    out.unassignedOnly = true
  } else if (params.assigneeId) {
    out.assigneeId = params.assigneeId
  }
  if (params.dueFrom) out.dueFrom = params.dueFrom
  if (params.dueTo) out.dueTo = params.dueTo
  if (params.labelIds && params.labelIds.length > 0) out.labelIds = params.labelIds.join(',')
  return out
}

export async function listProjectTasksApi(
  projectId: string,
  params: TaskQueryParams,
): Promise<PageResponse<TaskItem>> {
  const res = await apiClient.get<ApiResponse<PageResponse<TaskItem>>>(
    `/projects/${projectId}/tasks`,
    { params: cleanParams(params) },
  )
  return res.data.data
}

export async function listWorkspaceTasksApi(
  workspaceId: string,
  params: TaskQueryParams & { projectId?: string },
): Promise<PageResponse<TaskItem>> {
  const cleaned = cleanParams(params)
  if (params.projectId) {
    cleaned.projectId = params.projectId
  }
  const res = await apiClient.get<ApiResponse<PageResponse<TaskItem>>>(
    `/workspaces/${workspaceId}/tasks`,
    { params: cleaned },
  )
  return res.data.data
}

export async function listAssignedToMeApi(
  params: TaskQueryParams & { workspaceId?: string },
): Promise<PageResponse<TaskItem>> {
  const cleaned = cleanParams(params)
  if (params.workspaceId) {
    cleaned.workspaceId = params.workspaceId
  }
  const res = await apiClient.get<ApiResponse<PageResponse<TaskItem>>>('/tasks/assigned-to-me', {
    params: cleaned,
  })
  return res.data.data
}

export async function getTaskApi(taskId: string): Promise<TaskItem> {
  const res = await apiClient.get<ApiResponse<TaskItem>>(`/tasks/${taskId}`)
  return res.data.data
}

export async function createTaskApi(
  projectId: string,
  payload: {
    title: string
    description?: string
    status?: TaskStatus
    priority?: TaskPriority
    assigneeId?: string | null
    dueDate?: string | null
    estimatedMinutes?: number | null
    labelIds?: string[]
  },
): Promise<TaskItem> {
  const res = await apiClient.post<ApiResponse<TaskItem>>(`/projects/${projectId}/tasks`, payload)
  return res.data.data
}

export async function updateTaskApi(
  taskId: string,
  payload: {
    title: string
    description?: string
    status: TaskStatus
    priority: TaskPriority
    assigneeId?: string | null
    dueDate?: string | null
    estimatedMinutes?: number | null
    labelIds?: string[]
    version?: number
  },
): Promise<TaskItem> {
  const res = await apiClient.patch<ApiResponse<TaskItem>>(`/tasks/${taskId}`, payload)
  return res.data.data
}

export async function updateTaskStatusApi(taskId: string, status: TaskStatus): Promise<TaskItem> {
  const res = await apiClient.patch<ApiResponse<TaskItem>>(`/tasks/${taskId}/status`, {
    status,
  })
  return res.data.data
}

export async function moveTaskApi(
  taskId: string,
  payload: {
    targetStatus: TaskStatus
    targetIndex: number
    version?: number
  },
): Promise<TaskItem> {
  const res = await apiClient.patch<ApiResponse<TaskItem>>(`/tasks/${taskId}/move`, payload)
  return res.data.data
}

export async function updateTaskAssigneeApi(
  taskId: string,
  assigneeId: string | null,
): Promise<TaskItem> {
  const res = await apiClient.patch<ApiResponse<TaskItem>>(`/tasks/${taskId}/assignee`, {
    assigneeId,
  })
  return res.data.data
}

export async function deleteTaskApi(taskId: string): Promise<void> {
  await apiClient.delete(`/tasks/${taskId}`)
}

export async function attachLabelApi(taskId: string, labelId: string): Promise<TaskItem> {
  const res = await apiClient.post<ApiResponse<TaskItem>>(`/tasks/${taskId}/labels/${labelId}`)
  return res.data.data
}

export async function detachLabelApi(taskId: string, labelId: string): Promise<TaskItem> {
  const res = await apiClient.delete<ApiResponse<TaskItem>>(`/tasks/${taskId}/labels/${labelId}`)
  return res.data.data
}

export async function listWorkspaceLabelsApi(workspaceId: string): Promise<Label[]> {
  const res = await apiClient.get<ApiResponse<Label[]>>(`/workspaces/${workspaceId}/labels`)
  return res.data.data
}

export async function createLabelApi(
  workspaceId: string,
  payload: { name: string; color: string },
): Promise<Label> {
  const res = await apiClient.post<ApiResponse<Label>>(`/workspaces/${workspaceId}/labels`, payload)
  return res.data.data
}

export async function deleteLabelApi(workspaceId: string, labelId: string): Promise<void> {
  await apiClient.delete(`/workspaces/${workspaceId}/labels/${labelId}`)
}

export async function listSubtasksApi(taskId: string): Promise<Subtask[]> {
  const res = await apiClient.get<ApiResponse<Subtask[]>>(`/tasks/${taskId}/subtasks`)
  return res.data.data
}

export async function createSubtaskApi(taskId: string, title: string): Promise<Subtask> {
  const res = await apiClient.post<ApiResponse<Subtask>>(`/tasks/${taskId}/subtasks`, {
    title,
  })
  return res.data.data
}

export async function updateSubtaskApi(
  taskId: string,
  subtaskId: string,
  payload: { title?: string; completed?: boolean; position?: number },
): Promise<Subtask> {
  const res = await apiClient.patch<ApiResponse<Subtask>>(
    `/tasks/${taskId}/subtasks/${subtaskId}`,
    payload,
  )
  return res.data.data
}

export async function reorderSubtasksApi(
  taskId: string,
  orderedSubtaskIds: string[],
): Promise<Subtask[]> {
  const res = await apiClient.put<ApiResponse<Subtask[]>>(`/tasks/${taskId}/subtasks/reorder`, {
    orderedSubtaskIds,
  })
  return res.data.data
}

export async function deleteSubtaskApi(taskId: string, subtaskId: string): Promise<void> {
  await apiClient.delete(`/tasks/${taskId}/subtasks/${subtaskId}`)
}
