import { apiClient } from '@/lib/api/client'
import type {
  ActivityEventItem,
  AnalyticsOverview,
  ApiResponse,
  CalendarResponse,
  MilestoneItem,
  NotificationItem,
  NotificationPreference,
  NotificationType,
  PageResponse,
  TaskComment,
  TaskItem,
  TaskPriority,
  TaskStatus,
  WatcherItem,
} from '@/types/api'

// ============================================================================
// Task Comments & @Mentions
// ============================================================================

export async function listCommentsApi(
  taskId: string,
  page = 0,
  size = 20,
): Promise<PageResponse<TaskComment>> {
  const res = await apiClient.get<ApiResponse<PageResponse<TaskComment>>>(
    `/tasks/${taskId}/comments`,
    { params: { page, size } },
  )
  return res.data.data
}

export async function createCommentApi(
  taskId: string,
  payload: {
    body: string
    parentCommentId?: string | null
    mentionedUserIds?: string[]
  },
): Promise<TaskComment> {
  const res = await apiClient.post<ApiResponse<TaskComment>>(`/tasks/${taskId}/comments`, payload)
  return res.data.data
}

export async function updateCommentApi(
  commentId: string,
  payload: { body: string; mentionedUserIds?: string[] },
): Promise<TaskComment> {
  const res = await apiClient.patch<ApiResponse<TaskComment>>(`/comments/${commentId}`, payload)
  return res.data.data
}

export async function deleteCommentApi(commentId: string): Promise<void> {
  await apiClient.delete(`/comments/${commentId}`)
}

// ============================================================================
// Task Watchers
// ============================================================================

export async function listWatchersApi(taskId: string): Promise<WatcherItem[]> {
  const res = await apiClient.get<ApiResponse<WatcherItem[]>>(`/tasks/${taskId}/watchers`)
  return res.data.data
}

export async function followTaskApi(taskId: string): Promise<WatcherItem[]> {
  const res = await apiClient.post<ApiResponse<WatcherItem[]>>(`/tasks/${taskId}/watch`)
  return res.data.data
}

export async function unfollowTaskApi(taskId: string): Promise<void> {
  await apiClient.delete(`/tasks/${taskId}/watch`)
}

// ============================================================================
// Notifications & Preferences
// ============================================================================

export async function listNotificationsApi(params: {
  unreadOnly?: boolean
  type?: NotificationType | ''
  page?: number
  size?: number
}): Promise<PageResponse<NotificationItem>> {
  const query: Record<string, unknown> = {
    unreadOnly: Boolean(params.unreadOnly),
    page: params.page ?? 0,
    size: params.size ?? 20,
  }
  if (params.type) query.type = params.type
  const res = await apiClient.get<ApiResponse<PageResponse<NotificationItem>>>('/notifications', {
    params: query,
  })
  return res.data.data
}

export async function getUnreadNotificationCountApi(): Promise<number> {
  const res = await apiClient.get<ApiResponse<{ unreadCount: number }>>(
    '/notifications/unread-count',
  )
  return res.data.data.unreadCount
}

export async function markNotificationReadApi(notificationId: string): Promise<NotificationItem> {
  const res = await apiClient.patch<ApiResponse<NotificationItem>>(
    `/notifications/${notificationId}/read`,
  )
  return res.data.data
}

export async function markAllNotificationsReadApi(): Promise<number> {
  const res = await apiClient.post<ApiResponse<{ markedRead: number }>>('/notifications/read-all')
  return res.data.data.markedRead
}

export async function deleteNotificationApi(notificationId: string): Promise<void> {
  await apiClient.delete(`/notifications/${notificationId}`)
}

export async function getNotificationPreferencesApi(): Promise<NotificationPreference> {
  const res = await apiClient.get<ApiResponse<NotificationPreference>>(
    '/users/me/notification-preferences',
  )
  return res.data.data
}

export async function updateNotificationPreferencesApi(
  payload: Partial<Omit<NotificationPreference, 'userId' | 'updatedAt'>>,
): Promise<NotificationPreference> {
  const res = await apiClient.patch<ApiResponse<NotificationPreference>>(
    '/users/me/notification-preferences',
    payload,
  )
  return res.data.data
}

// ============================================================================
// Activity Feeds
// ============================================================================

export async function listWorkspaceActivityApi(
  workspaceId: string,
  params: { actionType?: string; page?: number; size?: number } = {},
): Promise<PageResponse<ActivityEventItem>> {
  const query: Record<string, unknown> = {
    page: params.page ?? 0,
    size: params.size ?? 25,
  }
  if (params.actionType) query.actionType = params.actionType
  const res = await apiClient.get<ApiResponse<PageResponse<ActivityEventItem>>>(
    `/workspaces/${workspaceId}/activity`,
    { params: query },
  )
  return res.data.data
}

export async function listProjectActivityApi(
  projectId: string,
  params: { actionType?: string; page?: number; size?: number } = {},
): Promise<PageResponse<ActivityEventItem>> {
  const query: Record<string, unknown> = {
    page: params.page ?? 0,
    size: params.size ?? 25,
  }
  if (params.actionType) query.actionType = params.actionType
  const res = await apiClient.get<ApiResponse<PageResponse<ActivityEventItem>>>(
    `/projects/${projectId}/activity`,
    { params: query },
  )
  return res.data.data
}

export async function listTaskActivityApi(
  taskId: string,
  params: { actionType?: string; page?: number; size?: number } = {},
): Promise<PageResponse<ActivityEventItem>> {
  const query: Record<string, unknown> = {
    page: params.page ?? 0,
    size: params.size ?? 30,
  }
  if (params.actionType) query.actionType = params.actionType
  const res = await apiClient.get<ApiResponse<PageResponse<ActivityEventItem>>>(
    `/tasks/${taskId}/activity`,
    { params: query },
  )
  return res.data.data
}

// ============================================================================
// Milestones & Calendar
// ============================================================================

export async function listProjectMilestonesApi(projectId: string): Promise<MilestoneItem[]> {
  const res = await apiClient.get<ApiResponse<MilestoneItem[]>>(`/projects/${projectId}/milestones`)
  return res.data.data
}

export async function createMilestoneApi(
  projectId: string,
  payload: { title: string; description?: string; targetDate: string },
): Promise<MilestoneItem> {
  const res = await apiClient.post<ApiResponse<MilestoneItem>>(
    `/projects/${projectId}/milestones`,
    payload,
  )
  return res.data.data
}

export async function updateMilestoneApi(
  milestoneId: string,
  payload: {
    title?: string
    description?: string
    targetDate?: string
    completed?: boolean
  },
): Promise<MilestoneItem> {
  const res = await apiClient.patch<ApiResponse<MilestoneItem>>(
    `/milestones/${milestoneId}`,
    payload,
  )
  return res.data.data
}

export async function deleteMilestoneApi(milestoneId: string): Promise<void> {
  await apiClient.delete(`/milestones/${milestoneId}`)
}

export async function getWorkspaceCalendarApi(
  workspaceId: string,
  params: {
    from: string
    to: string
    projectId?: string
    assigneeId?: string
    status?: TaskStatus | ''
    priority?: TaskPriority | ''
  },
): Promise<CalendarResponse> {
  const query: Record<string, unknown> = {
    from: params.from,
    to: params.to,
  }
  if (params.projectId) query.projectId = params.projectId
  if (params.assigneeId) query.assigneeId = params.assigneeId
  if (params.status) query.status = params.status
  if (params.priority) query.priority = params.priority
  const res = await apiClient.get<ApiResponse<CalendarResponse>>(
    `/workspaces/${workspaceId}/calendar`,
    { params: query },
  )
  return res.data.data
}

export async function updateTaskDueDateApi(
  taskId: string,
  dueDate: string | null,
  version?: number,
): Promise<TaskItem> {
  const res = await apiClient.patch<ApiResponse<TaskItem>>(`/tasks/${taskId}/due-date`, {
    dueDate,
    version,
  })
  return res.data.data
}

// ============================================================================
// Analytics & CSV Exports
// ============================================================================

export interface AnalyticsFilterParams {
  from?: string
  to?: string
  projectId?: string
  assigneeId?: string
  status?: TaskStatus | ''
  priority?: TaskPriority | ''
  includeArchived?: boolean
}

function cleanAnalyticsParams(params: AnalyticsFilterParams): Record<string, unknown> {
  const out: Record<string, unknown> = {}
  if (params.from) out.from = params.from
  if (params.to) out.to = params.to
  if (params.projectId) out.projectId = params.projectId
  if (params.assigneeId) out.assigneeId = params.assigneeId
  if (params.status) out.status = params.status
  if (params.priority) out.priority = params.priority
  if (params.includeArchived) out.includeArchived = true
  return out
}

export async function getAnalyticsOverviewApi(
  workspaceId: string,
  params: AnalyticsFilterParams,
): Promise<AnalyticsOverview> {
  const res = await apiClient.get<ApiResponse<AnalyticsOverview>>(
    `/workspaces/${workspaceId}/analytics/overview`,
    { params: cleanAnalyticsParams(params) },
  )
  return res.data.data
}

export async function downloadTaskReportCsvApi(
  workspaceId: string,
  params: AnalyticsFilterParams & {
    reportType?: 'ALL' | 'COMPLETION' | 'OVERDUE' | 'FILTERED'
  },
): Promise<Blob> {
  const query = cleanAnalyticsParams(params)
  if (params.reportType) query.reportType = params.reportType
  const res = await apiClient.get(`/workspaces/${workspaceId}/reports/tasks`, {
    params: query,
    headers: { Accept: 'text/csv, */*' },
    responseType: 'blob',
  })
  return res.data as Blob
}

export async function downloadWorkloadReportCsvApi(
  workspaceId: string,
  params: AnalyticsFilterParams,
): Promise<Blob> {
  const res = await apiClient.get(`/workspaces/${workspaceId}/reports/workload`, {
    params: cleanAnalyticsParams(params),
    headers: { Accept: 'text/csv, */*' },
    responseType: 'blob',
  })
  return res.data as Blob
}
