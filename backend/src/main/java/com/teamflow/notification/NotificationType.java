package com.teamflow.notification;

/**
 * Supported persistent & real-time notification event categories.
 */
public enum NotificationType {
    TASK_ASSIGNED,
    TASK_REASSIGNED,
    TASK_STATUS_CHANGED,
    TASK_PRIORITY_CHANGED,
    TASK_DUE_DATE_CHANGED,
    USER_MENTIONED,
    TASK_COMMENTED,
    COMMENT_REPLY,
    WORKSPACE_INVITATION,
    WORKSPACE_ROLE_CHANGED,
    DEADLINE_UPCOMING,
    DEADLINE_OVERDUE
}
