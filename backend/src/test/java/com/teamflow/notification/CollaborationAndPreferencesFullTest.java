package com.teamflow.notification;

import com.teamflow.activity.ActivityEventService;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.project.Project;
import com.teamflow.task.Subtask;
import com.teamflow.task.Task;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskStatus;
import com.teamflow.task.TaskWatcher;
import com.teamflow.task.TaskWatcherRepository;
import com.teamflow.task.TaskWatcherService;
import com.teamflow.task.WatcherResponse;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CollaborationAndPreferencesFullTest {

    @Mock private NotificationService notificationService;
    @Mock private ActivityEventService activityEventService;
    @Mock private TaskWatcherRepository watcherRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private UserRepository userRepository;
    @Mock private NotificationPreferenceRepository preferenceRepository;

    @Test
    void notificationPreferencesEnforceAllCategoriesAndKeepSecurityRoleAlertsActive() {
        NotificationPreferenceService service =
                new NotificationPreferenceService(preferenceRepository, userRepository);

        UUID userId = UUID.randomUUID();
        User user = User.builder().email("u@teamflow.local").fullName("User").passwordHash("h").active(true).build();
        ReflectionTestUtils.setField(user, "id", userId);

        when(preferenceRepository.findByUserId(userId)).thenReturn(Optional.empty());
        NotificationPreferenceResponse defaults = service.getPreferences(userId);
        assertThat(defaults.isInAppEnabled()).isTrue();
        assertThat(defaults.getReminderHoursBefore()).isEqualTo(24);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(preferenceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UpdateNotificationPreferenceRequest req = new UpdateNotificationPreferenceRequest();
        req.setTaskAssigned(false);
        req.setMentions(false);
        req.setCommentsAndReplies(false);
        req.setTaskUpdates(false);
        req.setDeadlineReminders(false);
        req.setWorkspaceInvitations(false);
        req.setEmailEnabled(true);
        req.setReminderHoursBefore(48);

        NotificationPreferenceResponse updated = service.updatePreferences(userId, req);
        assertThat(updated.getReminderHoursBefore()).isEqualTo(48);
        assertThat(updated.isEmailEnabled()).isTrue();

        NotificationPreference prefEntity = NotificationPreference.builder()
                .user(user)
                .taskAssigned(false).mentions(false).commentsAndReplies(false)
                .taskUpdates(false).deadlineReminders(false).workspaceInvitations(false)
                .inAppEnabled(true).emailEnabled(false)
                .build();
        assertThat(service.isTypeAllowedInApp(prefEntity, NotificationType.TASK_ASSIGNED)).isFalse();
        assertThat(service.isTypeAllowedInApp(prefEntity, NotificationType.USER_MENTIONED)).isFalse();
        assertThat(service.isTypeAllowedInApp(prefEntity, NotificationType.COMMENT_REPLY)).isFalse();
        assertThat(service.isTypeAllowedInApp(prefEntity, NotificationType.TASK_STATUS_CHANGED)).isFalse();
        assertThat(service.isTypeAllowedInApp(prefEntity, NotificationType.DEADLINE_OVERDUE)).isFalse();
        assertThat(service.isTypeAllowedInApp(prefEntity, NotificationType.WORKSPACE_INVITATION)).isFalse();
        // Security-critical role change cannot be muted
        assertThat(service.isTypeAllowedInApp(prefEntity, NotificationType.WORKSPACE_ROLE_CHANGED)).isTrue();
    }

    @Test
    void taskWatcherServiceGuardsMembershipAndAutoFollowInvariants() {
        TaskWatcherService watcherService = new TaskWatcherService(
                watcherRepository, taskRepository, workspaceMemberRepository, authorizationService);

        UUID wsId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        Project project = Project.builder().workspace(ws).projectKey("CORE").name("Core").build();
        User actor = User.builder().email("a@teamflow.local").fullName("Alex").passwordHash("h").build();
        ReflectionTestUtils.setField(actor, "id", userId);
        Task task = Task.builder().workspace(ws).project(project).taskKey("CORE-1").title("T").creator(actor).build();
        ReflectionTestUtils.setField(task, "id", taskId);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        WorkspaceMember member = WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.MEMBER).build();
        when(authorizationService.requirePermission(wsId, userId, WorkspacePermission.WORKSPACE_READ)).thenReturn(member);
        when(workspaceMemberRepository.existsByWorkspaceIdAndUserId(wsId, userId)).thenReturn(true);
        when(watcherRepository.existsByIdTaskIdAndIdUserId(taskId, userId)).thenReturn(false);

        watcherService.followTask(taskId, userId);
        verify(watcherRepository).save(any(TaskWatcher.class));

        // Cross-workspace outsider is ignored by autoFollow
        User outsider = User.builder().email("out@teamflow.local").fullName("Out").passwordHash("h").build();
        UUID outId = UUID.randomUUID();
        ReflectionTestUtils.setField(outsider, "id", outId);
        when(workspaceMemberRepository.existsByWorkspaceIdAndUserId(wsId, outId)).thenReturn(false);
        watcherService.autoFollow(task, outsider);
        verify(watcherRepository, never()).save(argThatUser(outId));

        watcherService.unfollowTask(taskId, userId);
        verify(watcherRepository).deleteByTaskIdAndUserId(taskId, userId);

        when(watcherRepository.findActiveByTaskIdAndWorkspaceId(taskId, wsId)).thenReturn(List.of());
        List<WatcherResponse> watchers = watcherService.listWatchers(taskId, userId);
        assertThat(watchers).isEmpty();

        when(taskRepository.findByIdWithDetails(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> watcherService.listWatchers(UUID.randomUUID(), userId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void collaborationNotifierCoordinatesActivityWatchersAndTargetedNotifications() {
        TaskWatcherService watcherService = new TaskWatcherService(
                watcherRepository, taskRepository, workspaceMemberRepository, authorizationService);
        CollaborationNotifier notifier = new CollaborationNotifier(
                notificationService, activityEventService, watcherService, userRepository);

        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        ReflectionTestUtils.setField(ws, "id", UUID.randomUUID());
        Project project = Project.builder().workspace(ws).projectKey("CORE").name("Core").build();
        ReflectionTestUtils.setField(project, "id", UUID.randomUUID());

        User actor = User.builder().email("actor@teamflow.local").fullName("Alex").passwordHash("h").active(true).build();
        ReflectionTestUtils.setField(actor, "id", UUID.randomUUID());
        User assignee = User.builder().email("dev@teamflow.local").fullName("Sam").passwordHash("h").active(true).build();
        ReflectionTestUtils.setField(assignee, "id", UUID.randomUUID());

        Task task = Task.builder()
                .workspace(ws).project(project).taskKey("CORE-9").title("Harden TLS")
                .creator(actor).assignee(assignee).status(TaskStatus.TODO).priority(TaskPriority.HIGH)
                .build();
        ReflectionTestUtils.setField(task, "id", UUID.randomUUID());

        when(workspaceMemberRepository.existsByWorkspaceIdAndUserId(eq(ws.getId()), any())).thenReturn(true);
        when(watcherRepository.findActiveByTaskIdAndWorkspaceId(task.getId(), ws.getId()))
                .thenReturn(List.of(TaskWatcher.builder().task(task).workspace(ws).user(assignee).build()));

        notifier.onWorkspaceCreated(ws, actor);
        notifier.onWorkspaceUpdated(ws, actor);
        notifier.onMemberJoined(ws, assignee, WorkspaceRole.MEMBER);
        notifier.onMemberRoleChanged(ws, actor, assignee, WorkspaceRole.MEMBER, WorkspaceRole.ADMIN);
        notifier.onOwnershipTransferred(ws, actor, assignee);
        notifier.onMemberRemovedOrLeft(ws, actor, assignee.getId(), "Member left", true);
        notifier.onProjectCreated(project, actor);
        notifier.onProjectUpdated(project, actor);
        notifier.onProjectArchived(project, actor, true);
        notifier.onTaskCreated(task, actor);
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setPriority(TaskPriority.URGENT);
        task.setDueDate(LocalDate.now().plusDays(2));
        notifier.onTaskUpdated(task, actor, null, TaskStatus.TODO, TaskPriority.HIGH, null);
        notifier.onSubtaskChange(task, actor, "SUBTASK_UPDATED", "Check HSTS");
        notifier.onLabelChange(task, actor, true, "Security");
        notifier.onTaskDeleted(task, actor);

        verify(activityEventService, atLeastOnce()).record(any(), any(), any(), any(), any(), any(), any(), any(), any());
        verify(notificationService, atLeastOnce()).notifyUser(
                eq(assignee), eq(actor), eq(ws), any(), any(), any(), any(), any(), any(), any());
    }

    private TaskWatcher argThatUser(UUID userId) {
        return org.mockito.ArgumentMatchers.argThat(w -> w != null && w.getUser() != null && userId.equals(w.getUser().getId()));
    }
}
