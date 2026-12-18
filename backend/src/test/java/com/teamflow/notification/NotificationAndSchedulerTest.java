package com.teamflow.notification;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.auth.EmailService;
import com.teamflow.auth.JwtService;
import com.teamflow.project.Project;
import com.teamflow.task.Task;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskStatus;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceMemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationAndSchedulerTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private NotificationPreferenceRepository preferenceRepository;
    @Mock private NotificationDeliveryRecordRepository deliveryRecordRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private UserRepository userRepository;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private EmailService emailService;

    @Test
    void respectsPreferencesAndDeduplicationAndSecurityAlertsAlwaysDeliver() {
        NotificationPreferenceService prefService =
                new NotificationPreferenceService(preferenceRepository, userRepository);
        NotificationService notificationService = new NotificationService(
                notificationRepository, preferenceRepository, prefService, messagingTemplate, emailService);

        UUID recipientId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        User recipient = User.builder().email("r@t.dev").fullName("Recip").passwordHash("x").active(true).build();
        recipient.setId(recipientId);
        User actor = User.builder().email("a@t.dev").fullName("Actor").passwordHash("x").active(true).build();
        actor.setId(actorId);
        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(UUID.randomUUID());

        NotificationPreference pref = NotificationPreference.builder()
                .user(recipient)
                .mentions(false)
                .inAppEnabled(true)
                .build();
        when(preferenceRepository.findByUserId(recipientId)).thenReturn(Optional.of(pref));

        // Mention disabled -> suppressed cleanly
        NotificationResponse suppressed = notificationService.notifyUser(
                recipient, actor, ws, NotificationType.USER_MENTIONED,
                "Mention", "Hi", "TASK", UUID.randomUUID(), "/tasks/1", "dedupe-1");
        assertThat(suppressed).isNull();
        verify(notificationRepository, never()).save(any());

        // Security-critical role change cannot be suppressed by mentions=false
        when(notificationRepository.existsRecentDuplicate(eq(recipientId), eq("role-key"), any())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(UUID.randomUUID());
            return n;
        });

        NotificationResponse roleAlert = notificationService.notifyUser(
                recipient, actor, ws, NotificationType.WORKSPACE_ROLE_CHANGED,
                "Role updated", "You are now ADMIN", "WORKSPACE", ws.getId(), "/members", "role-key");
        assertThat(roleAlert).isNotNull();
        verify(messagingTemplate).convertAndSendToUser(
                eq(recipientId.toString()), eq("/queue/notifications"), any(NotificationResponse.class));
    }

    @Test
    void schedulerPreventsDuplicateRemindersAcrossInstances() {
        NotificationService mockNotificationService = mock(NotificationService.class);
        DeadlineReminderScheduler scheduler = new DeadlineReminderScheduler(
                taskRepository, preferenceRepository, deliveryRecordRepository,
                workspaceMemberRepository, mockNotificationService);
        ReflectionTestUtils.setField(scheduler, "remindersEnabled", true);

        UUID wsId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        Project proj = Project.builder().workspace(ws).projectKey("ENG").name("Core").build();
        proj.setId(UUID.randomUUID());
        User assignee = User.builder().email("u@t.dev").fullName("User").passwordHash("x").active(true).timezone("UTC").build();
        assignee.setId(userId);
        Task dueToday = Task.builder()
                .workspace(ws).project(proj).taskKey("ENG-7").title("Ship Phase 6")
                .creator(assignee).assignee(assignee).status(TaskStatus.IN_PROGRESS)
                .dueDate(LocalDate.now(ZoneOffset.UTC))
                .build();
        dueToday.setId(taskId);

        when(taskRepository.findOpenAssignedWithDueDateUpTo(any())).thenReturn(List.of(dueToday));
        when(workspaceMemberRepository.existsByWorkspaceIdAndUserId(wsId, userId)).thenReturn(true);
        when(preferenceRepository.findByUserId(userId)).thenReturn(Optional.empty());
        when(deliveryRecordRepository.claimReminderDelivery(eq(userId), eq(taskId), eq("DUE_TODAY"), any()))
                .thenReturn(1)  // first instance claims lock row
                .thenReturn(0); // second instance loses ON CONFLICT DO NOTHING

        int firstRun = scheduler.processDeadlineReminders();
        int secondRun = scheduler.processDeadlineReminders();

        assertThat(firstRun).isEqualTo(1);
        assertThat(secondRun).isEqualTo(0);
        verify(mockNotificationService).notifyUser(
                eq(assignee), eq(null), eq(ws), eq(NotificationType.DEADLINE_UPCOMING),
                any(), any(), eq("TASK"), eq(taskId), any(), eq(null));
    }

    @Test
    void stompInterceptorBlocksUnauthenticatedAndCrossUserSubscriptions() {
        JwtService jwtService = mock(JwtService.class);
        StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor(jwtService, userRepository);
        MessageChannel channel = mock(MessageChannel.class);

        // Missing token on CONNECT -> denied
        StompHeaderAccessor noAuthConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        noAuthConnect.setLeaveMutable(true);
        Message<?> noAuthMsg = MessageBuilder.createMessage(new byte[0], noAuthConnect.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(noAuthMsg, channel))
                .isInstanceOf(AccessDeniedException.class);

        // Valid token on CONNECT -> sets user StompPrincipal
        UUID userId = UUID.randomUUID();
        User activeUser = User.builder().email("u@t.dev").fullName("User").passwordHash("x").active(true).build();
        activeUser.setId(userId);
        AuthenticatedUser principal = new AuthenticatedUser(userId, "u@t.dev", "User");
        when(jwtService.parseAndValidate("good-jwt")).thenReturn(Optional.of(principal));
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));

        StompHeaderAccessor validConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        validConnect.addNativeHeader("Authorization", "Bearer good-jwt");
        validConnect.setLeaveMutable(true);
        Message<?> connectedMsg = interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], validConnect.getMessageHeaders()), channel);
        StompHeaderAccessor afterConnect = StompHeaderAccessor.wrap(connectedMsg);
        assertThat(afterConnect.getUser()).isNotNull();
        assertThat(afterConnect.getUser().getName()).isEqualTo(userId.toString());

        // Subscribe to authorized /user/queue/notifications -> allowed
        StompHeaderAccessor okSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        okSub.setUser(afterConnect.getUser());
        okSub.setDestination("/user/queue/notifications");
        interceptor.preSend(MessageBuilder.createMessage(new byte[0], okSub.getMessageHeaders()), channel);

        // Subscribe to another destination -> blocked
        StompHeaderAccessor badSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        badSub.setUser(afterConnect.getUser());
        badSub.setDestination("/topic/private-other");
        Message<?> badSubMsg = MessageBuilder.createMessage(new byte[0], badSub.getMessageHeaders());
        assertThatThrownBy(() -> interceptor.preSend(badSubMsg, channel))
                .isInstanceOf(AccessDeniedException.class);
    }
}
