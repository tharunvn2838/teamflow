package com.teamflow.notification;

import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Manages persisted per-user notification category and delivery preferences.
 */
@Service
@RequiredArgsConstructor
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository preferenceRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public NotificationPreferenceResponse getPreferences(UUID userId) {
        return preferenceRepository.findByUserId(userId)
                .map(this::toResponse)
                .orElseGet(() -> defaultResponse(userId));
    }

    @Transactional
    public NotificationPreferenceResponse updatePreferences(
            UUID userId, UpdateNotificationPreferenceRequest request) {
        NotificationPreference pref = preferenceRepository.findByUserId(userId)
                .orElseGet(() -> {
                    User user = userRepository.findById(userId)
                            .filter(User::isActive)
                            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
                    return NotificationPreference.builder().user(user).build();
                });

        if (request.getTaskAssigned() != null) pref.setTaskAssigned(request.getTaskAssigned());
        if (request.getMentions() != null) pref.setMentions(request.getMentions());
        if (request.getCommentsAndReplies() != null) pref.setCommentsAndReplies(request.getCommentsAndReplies());
        if (request.getTaskUpdates() != null) pref.setTaskUpdates(request.getTaskUpdates());
        if (request.getDeadlineReminders() != null) pref.setDeadlineReminders(request.getDeadlineReminders());
        if (request.getWorkspaceInvitations() != null) pref.setWorkspaceInvitations(request.getWorkspaceInvitations());
        if (request.getInAppEnabled() != null) pref.setInAppEnabled(request.getInAppEnabled());
        if (request.getEmailEnabled() != null) pref.setEmailEnabled(request.getEmailEnabled());
        if (request.getReminderHoursBefore() != null) pref.setReminderHoursBefore(request.getReminderHoursBefore());

        NotificationPreference saved = preferenceRepository.save(pref);
        return toResponse(saved);
    }

    public boolean isTypeAllowedInApp(NotificationPreference pref, NotificationType type) {
        if (pref == null) {
            return isCategoryEnabled(null, type);
        }
        return pref.isInAppEnabled() && isCategoryEnabled(pref, type);
    }

    public boolean isCategoryEnabled(NotificationPreference pref, NotificationType type) {
        if (pref == null) {
            return true;
        }
        return switch (type) {
            case TASK_ASSIGNED, TASK_REASSIGNED -> pref.isTaskAssigned();
            case USER_MENTIONED -> pref.isMentions();
            case TASK_COMMENTED, COMMENT_REPLY -> pref.isCommentsAndReplies();
            case TASK_STATUS_CHANGED, TASK_PRIORITY_CHANGED, TASK_DUE_DATE_CHANGED -> pref.isTaskUpdates();
            case DEADLINE_UPCOMING, DEADLINE_OVERDUE -> pref.isDeadlineReminders();
            case WORKSPACE_INVITATION -> pref.isWorkspaceInvitations();
            case WORKSPACE_ROLE_CHANGED -> true; // security/permission-critical notification always active
        };
    }

    private NotificationPreferenceResponse toResponse(NotificationPreference p) {
        return NotificationPreferenceResponse.builder()
                .userId(p.getUser().getId())
                .taskAssigned(p.isTaskAssigned())
                .mentions(p.isMentions())
                .commentsAndReplies(p.isCommentsAndReplies())
                .taskUpdates(p.isTaskUpdates())
                .deadlineReminders(p.isDeadlineReminders())
                .workspaceInvitations(p.isWorkspaceInvitations())
                .inAppEnabled(p.isInAppEnabled())
                .emailEnabled(p.isEmailEnabled())
                .reminderHoursBefore(p.getReminderHoursBefore())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private NotificationPreferenceResponse defaultResponse(UUID userId) {
        return NotificationPreferenceResponse.builder()
                .userId(userId)
                .taskAssigned(true)
                .mentions(true)
                .commentsAndReplies(true)
                .taskUpdates(true)
                .deadlineReminders(true)
                .workspaceInvitations(true)
                .inAppEnabled(true)
                .emailEnabled(false)
                .reminderHoursBefore(24)
                .updatedAt(null)
                .build();
    }
}
