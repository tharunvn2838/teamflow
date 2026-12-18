package com.teamflow.notification;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateNotificationPreferenceRequest {

    private Boolean taskAssigned;
    private Boolean mentions;
    private Boolean commentsAndReplies;
    private Boolean taskUpdates;
    private Boolean deadlineReminders;
    private Boolean workspaceInvitations;
    private Boolean inAppEnabled;
    private Boolean emailEnabled;

    @Min(value = 1, message = "Reminder window must be at least 1 hour")
    @Max(value = 168, message = "Reminder window cannot exceed 168 hours")
    private Integer reminderHoursBefore;
}
