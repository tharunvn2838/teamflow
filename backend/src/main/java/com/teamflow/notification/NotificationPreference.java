package com.teamflow.notification;

import com.teamflow.common.entity.BaseEntity;
import com.teamflow.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Per-user notification channel & category preferences.
 */
@Entity
@Table(name = "notification_preferences")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPreference extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "task_assigned", nullable = false)
    @Builder.Default
    private boolean taskAssigned = true;

    @Column(name = "mentions", nullable = false)
    @Builder.Default
    private boolean mentions = true;

    @Column(name = "comments_and_replies", nullable = false)
    @Builder.Default
    private boolean commentsAndReplies = true;

    @Column(name = "task_updates", nullable = false)
    @Builder.Default
    private boolean taskUpdates = true;

    @Column(name = "deadline_reminders", nullable = false)
    @Builder.Default
    private boolean deadlineReminders = true;

    @Column(name = "workspace_invitations", nullable = false)
    @Builder.Default
    private boolean workspaceInvitations = true;

    @Column(name = "in_app_enabled", nullable = false)
    @Builder.Default
    private boolean inAppEnabled = true;

    @Column(name = "email_enabled", nullable = false)
    @Builder.Default
    private boolean emailEnabled = false;

    @Column(name = "reminder_hours_before", nullable = false)
    @Builder.Default
    private int reminderHoursBefore = 24;
}
