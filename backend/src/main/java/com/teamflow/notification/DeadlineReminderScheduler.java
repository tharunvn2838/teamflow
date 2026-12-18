package com.teamflow.notification;

import com.teamflow.common.metrics.TeamFlowMetrics;
import com.teamflow.task.Task;
import com.teamflow.task.TaskRepository;
import com.teamflow.user.User;
import com.teamflow.workspace.WorkspaceMemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Multi-instance safe scheduled job checking upcoming, due-today, and overdue task deadlines.
 * Uses database unique-constraint delivery claiming (INSERT ... ON CONFLICT DO NOTHING)
 * so horizontally scaled instances never duplicate reminders.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeadlineReminderScheduler {

    private final TaskRepository taskRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final NotificationDeliveryRecordRepository deliveryRecordRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final NotificationService notificationService;

    @Autowired(required = false)
    private TeamFlowMetrics metrics;

    @Value("${app.reminders.enabled:true}")
    private boolean remindersEnabled;

    @Scheduled(
            fixedDelayString = "${app.reminders.poll-interval-ms:300000}",
            initialDelayString = "${app.reminders.initial-delay-ms:60000}"
    )
    @Transactional
    public int processDeadlineReminders() {
        if (!remindersEnabled) {
            return 0;
        }
        // Query generously up to UTC today + 8 days to safely capture max 168h preference across all timezones.
        LocalDate queryBound = LocalDate.now(ZoneOffset.UTC).plusDays(8);
        List<Task> candidates = taskRepository.findOpenAssignedWithDueDateUpTo(queryBound);

        int sent = 0;
        for (Task task : candidates) {
            User assignee = task.getAssignee();
            if (assignee == null || !assignee.isActive()) {
                continue;
            }
            if (!workspaceMemberRepository.existsByWorkspaceIdAndUserId(
                    task.getWorkspace().getId(), assignee.getId())) {
                continue;
            }

            NotificationPreference pref = preferenceRepository.findByUserId(assignee.getId()).orElse(null);
            if (pref != null && (!pref.isDeadlineReminders() || (!pref.isInAppEnabled() && !pref.isEmailEnabled()))) {
                continue;
            }

            ZoneId userZone = resolveZone(assignee.getTimezone());
            LocalDate userToday = LocalDate.now(userZone);
            LocalDate dueDate = task.getDueDate();

            String kind;
            NotificationType type;
            String title;
            String message;

            int hoursBefore = pref != null ? pref.getReminderHoursBefore() : 24;
            int daysAhead = Math.max(1, (int) Math.ceil(hoursBefore / 24.0));

            if (dueDate.isBefore(userToday)) {
                kind = "OVERDUE";
                type = NotificationType.DEADLINE_OVERDUE;
                title = task.getTaskKey() + " is overdue";
                message = "\"" + task.getTitle() + "\" was due on " + dueDate + ".";
            } else if (dueDate.isEqual(userToday)) {
                kind = "DUE_TODAY";
                type = NotificationType.DEADLINE_UPCOMING;
                title = task.getTaskKey() + " is due today";
                message = "\"" + task.getTitle() + "\" is due today (" + dueDate + ").";
            } else if (!dueDate.isAfter(userToday.plusDays(daysAhead))) {
                kind = "UPCOMING";
                type = NotificationType.DEADLINE_UPCOMING;
                title = task.getTaskKey() + " deadline approaching";
                message = "\"" + task.getTitle() + "\" is due on " + dueDate + ".";
            } else {
                continue;
            }

            int claimed = deliveryRecordRepository.claimReminderDelivery(
                    assignee.getId(), task.getId(), kind, userToday);
            if (claimed > 0) {
                String actionUrl = "/projects/" + task.getProject().getId() + "?task=" + task.getId();
                notificationService.notifyUser(
                        assignee,
                        null,
                        task.getWorkspace(),
                        type,
                        title,
                        message,
                        "TASK",
                        task.getId(),
                        actionUrl,
                        null);
                if (metrics != null) {
                    metrics.incrementRemindersSent();
                }
                sent++;
            }
        }
        if (sent > 0) {
            log.info("Processed deadline reminders: sent={}", sent);
        }
        return sent;
    }

    private ZoneId resolveZone(String tz) {
        if (tz == null || tz.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(tz.trim());
        } catch (DateTimeException ex) {
            return ZoneOffset.UTC;
        }
    }
}
