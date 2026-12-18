export interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
  timestamp: string
  correlationId?: string
}

export interface ApiErrorResponse {
  success: boolean
  status: number
  error: string
  message: string
  path: string
  correlationId?: string
  timestamp: string
  fieldErrors?: Record<string, string>
}

export interface HealthStatus {
  status: 'UP' | 'DEGRADED' | 'DOWN'
  service: string
  version: string
  activeProfile: string
  timestamp: string
  database: {
    status: 'UP' | 'DOWN'
    product: string
    version?: string
    flywaySchemaVersion?: string
    error?: string
  }
}

export interface User {
  id: string
  email: string
  fullName: string
  avatarUrl?: string | null
  emailVerified: boolean
  active: boolean
  timezone?: string
  createdAt: string
  updatedAt: string
}

export interface AuthResponse {
  accessToken: string
  tokenType: string
  expiresInSeconds: number
  user: User
}

export interface SessionInfo {
  id: string
  userAgent: string | null
  ipAddress: string | null
  createdAt: string
  expiresAt: string
  current: boolean
}

export type WorkspaceRole = 'OWNER' | 'ADMIN' | 'MEMBER' | 'VIEWER'

export type InvitationStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'REVOKED' | 'EXPIRED'

export interface Workspace {
  id: string
  name: string
  slug: string
  description: string | null
  ownerId: string
  ownerName: string
  currentUserRole: WorkspaceRole
  defaultMemberRole: WorkspaceRole
  allowMemberInvites: boolean
  memberCount: number
  version: number
  createdAt: string
  updatedAt: string
}

export interface WorkspaceMember {
  id: string
  userId: string
  email: string
  fullName: string
  avatarUrl: string | null
  role: WorkspaceRole
  joinedAt: string
}

export interface WorkspaceInvitation {
  id: string
  workspaceId: string
  workspaceName: string
  email: string
  role: WorkspaceRole
  status: InvitationStatus
  invitedByName: string
  invitedByEmail: string
  expiresAt: string
  createdAt: string
}

export interface InvitationPreview {
  id: string
  workspaceId: string
  workspaceName: string
  email: string
  role: WorkspaceRole
  status: InvitationStatus
  invitedByName: string
  expiresAt: string
  emailMatchesCurrentUser: boolean
}

export interface WorkspaceAuditLog {
  id: string
  action: string
  actorName: string
  actorEmail: string | null
  targetType: string | null
  targetId: string | null
  details: string | null
  createdAt: string
}

export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export type ProjectStatus = 'PLANNED' | 'ACTIVE' | 'ON_HOLD' | 'COMPLETED' | 'ARCHIVED'

export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'

export type TaskStatus = 'TODO' | 'IN_PROGRESS' | 'IN_REVIEW' | 'DONE'

export interface Project {
  id: string
  workspaceId: string
  projectKey: string
  name: string
  description: string | null
  status: ProjectStatus
  priority: TaskPriority
  leadId: string | null
  leadName: string | null
  startDate: string | null
  dueDate: string | null
  archivedAt: string | null
  createdById: string
  createdByName: string
  totalTasks: number
  completedTasks: number
  version: number
  createdAt: string
  updatedAt: string
}

export interface ProjectMember {
  id: string
  userId: string
  fullName: string
  email: string
  avatarUrl: string | null
  assignedAt: string
}

export interface Label {
  id: string
  workspaceId: string
  name: string
  color: string
  createdAt: string
}

export interface Subtask {
  id: string
  taskId: string
  title: string
  completed: boolean
  position: number
  createdAt: string
  updatedAt: string
}

export interface TaskItem {
  id: string
  workspaceId: string
  projectId: string
  projectName: string
  projectKey: string
  taskKey: string
  title: string
  description: string | null
  status: TaskStatus
  priority: TaskPriority
  creatorId: string
  creatorName: string
  assigneeId: string | null
  assigneeName: string | null
  assigneeEmail: string | null
  dueDate: string | null
  overdue: boolean
  estimatedMinutes: number | null
  position: number
  completedAt: string | null
  labels: Label[]
  subtaskCount: number
  completedSubtaskCount: number
  version: number
  createdAt: string
  updatedAt: string
}

export interface DashboardSummary {
  activeProjects: number
  totalTasks: number
  assignedToMe: number
  completedTasks: number
  overdueTasks: number
  projects: Project[]
  upcomingDeadlines: TaskItem[]
  recentlyUpdatedTasks: TaskItem[]
}

export interface CommentMention {
  userId: string
  fullName: string
  email: string
}

export interface TaskComment {
  id: string
  taskId: string
  workspaceId: string
  parentCommentId: string | null
  authorId: string
  authorName: string
  authorAvatarUrl: string | null
  body: string
  edited: boolean
  editedAt: string | null
  version: number
  createdAt: string
  updatedAt: string
  mentions: CommentMention[]
  replies: TaskComment[]
}

export interface WatcherItem {
  userId: string
  fullName: string
  email: string
  avatarUrl: string | null
  subscribedAt: string
}

export type NotificationType =
  | 'TASK_ASSIGNED'
  | 'TASK_REASSIGNED'
  | 'TASK_STATUS_CHANGED'
  | 'TASK_PRIORITY_CHANGED'
  | 'TASK_DUE_DATE_CHANGED'
  | 'USER_MENTIONED'
  | 'TASK_COMMENTED'
  | 'COMMENT_REPLY'
  | 'WORKSPACE_INVITATION'
  | 'WORKSPACE_ROLE_CHANGED'
  | 'DEADLINE_UPCOMING'
  | 'DEADLINE_OVERDUE'

export interface NotificationItem {
  id: string
  recipientId: string
  actorId: string | null
  actorName: string
  actorAvatarUrl: string | null
  workspaceId: string | null
  workspaceName: string | null
  type: NotificationType
  title: string
  message: string
  resourceType: string | null
  resourceId: string | null
  actionUrl: string | null
  read: boolean
  readAt: string | null
  createdAt: string
}

export interface NotificationPreference {
  userId: string
  taskAssigned: boolean
  mentions: boolean
  commentsAndReplies: boolean
  taskUpdates: boolean
  deadlineReminders: boolean
  workspaceInvitations: boolean
  inAppEnabled: boolean
  emailEnabled: boolean
  reminderHoursBefore: number
  updatedAt: string | null
}

export interface ActivityEventItem {
  id: string
  workspaceId: string
  projectId: string | null
  taskId: string | null
  actorId: string | null
  actorName: string
  actorAvatarUrl: string | null
  actionType: string
  resourceType: string
  resourceId: string
  description: string
  metadataJson: string | null
  createdAt: string
}

export interface MilestoneItem {
  id: string
  workspaceId: string
  projectId: string
  projectKey: string
  projectName: string
  title: string
  description: string | null
  targetDate: string
  completed: boolean
  completedAt: string | null
  createdById: string | null
  createdByName: string
  version: number
  createdAt: string
  updatedAt: string
}

export interface CalendarResponse {
  from: string
  to: string
  tasks: TaskItem[]
  milestones: MilestoneItem[]
}

export interface AnalyticsOverview {
  from: string
  to: string
  tasks: {
    totalTasks: number
    completedTasks: number
    pendingTasks: number
    inProgressTasks: number
    overdueTasks: number
    unassignedTasks: number
    completionRatePercent: number
    statusDistribution: Array<{ status: TaskStatus; count: number }>
    priorityDistribution: Array<{ priority: TaskPriority; count: number }>
  }
  projects: {
    activeProjects: number
    completedProjects: number
    overdueProjects: number
    projects: Array<{
      projectId: string
      projectKey: string
      projectName: string
      status: ProjectStatus
      dueDate: string | null
      totalTasks: number
      completedTasks: number
      overdueTasks: number
      completionRatePercent: number
    }>
    upcomingMilestones: MilestoneItem[]
  }
  workload: {
    unassignedTasks: number
    members: Array<{
      userId: string
      fullName: string
      avatarUrl: string | null
      assignedTasks: number
      completedTasks: number
      pendingTasks: number
      overdueTasks: number
    }>
  }
  trends: {
    from: string
    to: string
    averageCompletionHours: number | null
    completedWithDurationCount: number
    dailyTrends: Array<{
      date: string
      createdCount: number
      completedCount: number
      overdueSnapshotCount: number
    }>
  }
  metricDefinitions: Record<string, string>
}
