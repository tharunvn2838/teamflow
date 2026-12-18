package com.teamflow.notification;

import com.teamflow.activity.ActivityEventService;
import com.teamflow.project.Project;
import com.teamflow.task.Task;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskStatus;
import com.teamflow.task.TaskWatcherService;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Coordinates domain activity-event recording, automatic task subscriptions,
 * and deduplicated notifications without causing cyclic service dependencies.
 */
@Service
@RequiredArgsConstructor
public class CollaborationNotifier {

    private final NotificationService notificationService;
    private final ActivityEventService activityEventService;
    private final TaskWatcherService watcherService;
    private final UserRepository userRepository;

    public void onWorkspaceCreated(Workspace workspace, User actor) {
        activityEventService.record(
                workspace, null, null, actor,
                "WORKSPACE_CREATED", "WORKSPACE", workspace.getId(),
                actor.getFullName() + " created workspace '" + workspace.getName() + "'",
                Map.of("workspaceName", workspace.getName()));
    }

    public void onWorkspaceUpdated(Workspace workspace, User actor) {
        activityEventService.record(
                workspace, null, null, actor,
                "WORKSPACE_UPDATED", "WORKSPACE", workspace.getId(),
                actor.getFullName() + " updated workspace settings",
                Map.of("workspaceName", workspace.getName()));
    }

    public void onMemberInvited(Workspace workspace, User actor, String invitedEmail, WorkspaceRole role, UUID invitationId) {
        activityEventService.record(
                workspace, null, null, actor,
                "MEMBER_INVITED", "WORKSPACE", workspace.getId(),
                actor.getFullName() + " invited a user as " + role.name(),
                Map.of("role", role.name()));

        userRepository.findByEmailIgnoreCase(invitedEmail)
                .filter(User::isActive)
                .ifPresent(recipient -> notificationService.notifyUser(
                        recipient,
                        actor,
                        workspace,
                        NotificationType.WORKSPACE_INVITATION,
                        "Invitation to join " + workspace.getName(),
                        actor.getFullName() + " invited you as " + role.name(),
                        "INVITATION",
                        invitationId,
                        "/workspaces",
                        "invite:" + invitationId));
    }

    public void onMemberJoined(Workspace workspace, User joinedUser, WorkspaceRole role) {
        activityEventService.record(
                workspace, null, null, joinedUser,
                "MEMBER_JOINED", "MEMBER", joinedUser.getId(),
                joinedUser.getFullName() + " joined workspace as " + role.name(),
                Map.of("role", role.name()));
    }

    public void onMemberRoleChanged(
            Workspace workspace, User actor, User target, WorkspaceRole previousRole, WorkspaceRole newRole) {
        activityEventService.record(
                workspace, null, null, actor,
                "MEMBER_ROLE_CHANGED", "MEMBER", target.getId(),
                actor.getFullName() + " changed a member's role from " + previousRole + " to " + newRole,
                Map.of("fromRole", previousRole.name(), "toRole", newRole.name()));

        notificationService.notifyUser(
                target,
                actor,
                workspace,
                NotificationType.WORKSPACE_ROLE_CHANGED,
                "Your role in " + workspace.getName() + " changed",
                actor.getFullName() + " updated your workspace role to " + newRole.name(),
                "WORKSPACE",
                workspace.getId(),
                "/members",
                "role:" + workspace.getId() + ":" + target.getId() + ":" + newRole.name());
    }

    public void onMemberRemovedOrLeft(Workspace workspace, User actor, UUID removedUserId, String description, boolean left) {
        watcherService.revokeForWorkspaceMember(workspace.getId(), removedUserId);
        activityEventService.record(
                workspace, null, null, actor,
                left ? "MEMBER_LEFT" : "MEMBER_REMOVED", "MEMBER", removedUserId,
                description,
                Map.of());
    }

    public void onOwnershipTransferred(Workspace workspace, User previousOwner, User newOwner) {
        activityEventService.record(
                workspace, null, null, previousOwner,
                "OWNERSHIP_TRANSFERRED", "WORKSPACE", workspace.getId(),
                previousOwner.getFullName() + " transferred workspace ownership to " + newOwner.getFullName(),
                Map.of());

        notificationService.notifyUser(
                newOwner,
                previousOwner,
                workspace,
                NotificationType.WORKSPACE_ROLE_CHANGED,
                "Ownership transferred in " + workspace.getName(),
                previousOwner.getFullName() + " transferred workspace ownership to you",
                "WORKSPACE",
                workspace.getId(),
                "/workspaces/settings",
                "owner:" + workspace.getId() + ":" + newOwner.getId());
    }

    public void onProjectCreated(Project project, User actor) {
        activityEventService.record(
                project.getWorkspace(), project.getId(), null, actor,
                "PROJECT_CREATED", "PROJECT", project.getId(),
                actor.getFullName() + " created project " + project.getProjectKey() + " (" + project.getName() + ")",
                Map.of("projectKey", project.getProjectKey()));
    }

    public void onProjectUpdated(Project project, User actor) {
        activityEventService.record(
                project.getWorkspace(), project.getId(), null, actor,
                "PROJECT_UPDATED", "PROJECT", project.getId(),
                actor.getFullName() + " updated project " + project.getProjectKey(),
                Map.of("projectKey", project.getProjectKey(), "status", project.getStatus().name()));
    }

    public void onProjectArchived(Project project, User actor, boolean archived) {
        activityEventService.record(
                project.getWorkspace(), project.getId(), null, actor,
                archived ? "PROJECT_ARCHIVED" : "PROJECT_RESTORED", "PROJECT", project.getId(),
                actor.getFullName() + (archived ? " archived " : " restored ") + project.getProjectKey(),
                Map.of("projectKey", project.getProjectKey()));
    }

    public void onTaskCreated(Task task, User actor) {
        watcherService.autoFollow(task, actor);
        if (task.getAssignee() != null) {
            watcherService.autoFollow(task, task.getAssignee());
        }

        activityEventService.record(
                task.getWorkspace(), task.getProject().getId(), task.getId(), actor,
                "TASK_CREATED", "TASK", task.getId(),
                actor.getFullName() + " created " + task.getTaskKey() + ": " + task.getTitle(),
                Map.of("taskKey", task.getTaskKey(), "status", task.getStatus().name()));

        if (task.getAssignee() != null) {
            String url = taskUrl(task);
            notificationService.notifyUser(
                    task.getAssignee(),
                    actor,
                    task.getWorkspace(),
                    NotificationType.TASK_ASSIGNED,
                    "Assigned to " + task.getTaskKey(),
                    actor.getFullName() + " assigned you \"" + task.getTitle() + "\"",
                    "TASK",
                    task.getId(),
                    url,
                    "assign:" + task.getId() + ":" + task.getAssignee().getId());
        }
    }

    public void onTaskUpdated(
            Task task,
            User actor,
            User previousAssignee,
            TaskStatus previousStatus,
            TaskPriority previousPriority,
            LocalDate previousDueDate) {
        Workspace ws = task.getWorkspace();
        String url = taskUrl(task);
        Set<UUID> notifiedRecipients = new HashSet<>();

        // Assignment change
        UUID prevAssigneeId = previousAssignee != null ? previousAssignee.getId() : null;
        UUID newAssigneeId = task.getAssignee() != null ? task.getAssignee().getId() : null;
        boolean assigneeChanged = (prevAssigneeId == null && newAssigneeId != null)
                || (prevAssigneeId != null && !prevAssigneeId.equals(newAssigneeId));

        if (assigneeChanged) {
            String desc = task.getAssignee() != null
                    ? actor.getFullName() + " assigned " + task.getTaskKey() + " to " + task.getAssignee().getFullName()
                    : actor.getFullName() + " unassigned " + task.getTaskKey();
            activityEventService.record(
                    ws, task.getProject().getId(), task.getId(), actor,
                    "TASK_ASSIGNED", "TASK", task.getId(), desc,
                    Map.of("taskKey", task.getTaskKey()));

            if (task.getAssignee() != null) {
                watcherService.autoFollow(task, task.getAssignee());
                NotificationType type = previousAssignee == null
                        ? NotificationType.TASK_ASSIGNED
                        : NotificationType.TASK_REASSIGNED;
                notifiedRecipients.add(task.getAssignee().getId());
                notificationService.notifyUser(
                        task.getAssignee(),
                        actor,
                        ws,
                        type,
                        (type == NotificationType.TASK_ASSIGNED ? "Assigned to " : "Reassigned to ") + task.getTaskKey(),
                        actor.getFullName() + " assigned you \"" + task.getTitle() + "\"",
                        "TASK",
                        task.getId(),
                        url,
                        "assign:" + task.getId() + ":" + task.getAssignee().getId());
            }
        }

        // Status change
        if (previousStatus != null && previousStatus != task.getStatus()) {
            activityEventService.record(
                    ws, task.getProject().getId(), task.getId(), actor,
                    "TASK_STATUS_CHANGED", "TASK", task.getId(),
                    actor.getFullName() + " moved " + task.getTaskKey()
                            + " from " + formatStatus(previousStatus) + " to " + formatStatus(task.getStatus()),
                    Map.of("from", previousStatus.name(), "to", task.getStatus().name()));

            notifyWatchersAndAssignee(
                    task, actor, notifiedRecipients, NotificationType.TASK_STATUS_CHANGED,
                    task.getTaskKey() + " moved to " + formatStatus(task.getStatus()),
                    actor.getFullName() + " changed status to " + formatStatus(task.getStatus()),
                    url);
        }

        // Priority change
        if (previousPriority != null && previousPriority != task.getPriority()) {
            activityEventService.record(
                    ws, task.getProject().getId(), task.getId(), actor,
                    "TASK_PRIORITY_CHANGED", "TASK", task.getId(),
                    actor.getFullName() + " changed " + task.getTaskKey()
                            + " priority from " + previousPriority + " to " + task.getPriority(),
                    Map.of("from", previousPriority.name(), "to", task.getPriority().name()));

            notifyWatchersAndAssignee(
                    task, actor, notifiedRecipients, NotificationType.TASK_PRIORITY_CHANGED,
                    task.getTaskKey() + " priority set to " + task.getPriority(),
                    actor.getFullName() + " changed priority to " + task.getPriority(),
                    url);
        }

        // Due date change
        boolean dueChanged = (previousDueDate == null && task.getDueDate() != null)
                || (previousDueDate != null && !previousDueDate.equals(task.getDueDate()));
        if (dueChanged) {
            String dueStr = task.getDueDate() != null ? task.getDueDate().toString() : "cleared";
            activityEventService.record(
                    ws, task.getProject().getId(), task.getId(), actor,
                    "TASK_DUE_DATE_CHANGED", "TASK", task.getId(),
                    actor.getFullName() + " updated " + task.getTaskKey() + " due date (" + dueStr + ")",
                    Map.of("dueDate", dueStr));

            notifyWatchersAndAssignee(
                    task, actor, notifiedRecipients, NotificationType.TASK_DUE_DATE_CHANGED,
                    task.getTaskKey() + " due date updated",
                    actor.getFullName() + " set due date to " + dueStr,
                    url);
        }
    }

    public void onLabelChange(Task task, User actor, boolean attached, String labelName) {
        activityEventService.record(
                task.getWorkspace(), task.getProject().getId(), task.getId(), actor,
                attached ? "LABEL_ADDED" : "LABEL_REMOVED", "TASK", task.getId(),
                actor.getFullName() + (attached ? " added label '" : " removed label '")
                        + labelName + "' on " + task.getTaskKey(),
                Map.of("label", labelName));
    }

    public void onSubtaskChange(Task task, User actor, String action, String title) {
        activityEventService.record(
                task.getWorkspace(), task.getProject().getId(), task.getId(), actor,
                action, "TASK", task.getId(),
                actor.getFullName() + " updated subtask '" + title + "' on " + task.getTaskKey(),
                Map.of("subtaskTitle", title));
    }

    public void onTaskDeleted(Task task, User actor) {
        activityEventService.record(
                task.getWorkspace(), task.getProject().getId(), null, actor,
                "TASK_DELETED", "PROJECT", task.getProject().getId(),
                actor.getFullName() + " deleted task " + task.getTaskKey() + " (" + task.getTitle() + ")",
                Map.of("taskKey", task.getTaskKey()));
    }

    private void notifyWatchersAndAssignee(
            Task task,
            User actor,
            Set<UUID> alreadyNotified,
            NotificationType type,
            String title,
            String message,
            String url) {
        for (User watcher : watcherService.findActiveWatchers(task)) {
            if (!alreadyNotified.contains(watcher.getId())) {
                alreadyNotified.add(watcher.getId());
                notificationService.notifyUser(
                        watcher, actor, task.getWorkspace(), type, title, message,
                        "TASK", task.getId(), url,
                        type.name() + ":" + task.getId() + ":" + watcher.getId());
            }
        }
        if (task.getAssignee() != null && !alreadyNotified.contains(task.getAssignee().getId())) {
            alreadyNotified.add(task.getAssignee().getId());
            notificationService.notifyUser(
                    task.getAssignee(), actor, task.getWorkspace(), type, title, message,
                    "TASK", task.getId(), url,
                    type.name() + ":" + task.getId() + ":" + task.getAssignee().getId());
        }
    }

    private String taskUrl(Task task) {
        return "/projects/" + task.getProject().getId() + "?task=" + task.getId();
    }

    private String formatStatus(TaskStatus status) {
        return switch (status) {
            case TODO -> "To Do";
            case IN_PROGRESS -> "In Progress";
            case IN_REVIEW -> "In Review";
            case DONE -> "Done";
        };
    }
}
