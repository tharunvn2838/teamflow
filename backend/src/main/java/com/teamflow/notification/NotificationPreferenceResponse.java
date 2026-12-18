package com.teamflow.notification;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class NotificationPreferenceResponse {

    private final UUID userId;
    private final boolean taskAssigned;
    private final boolean mentions;
    private final boolean commentsAndReplies;
    private final boolean taskUpdates;
    private final boolean deadlineReminders;
    private final boolean workspaceInvitations;
    private final boolean inAppEnabled;
    private final boolean emailEnabled;
    private final int reminderHoursBefore;
    private final Instant updatedAt;
}
