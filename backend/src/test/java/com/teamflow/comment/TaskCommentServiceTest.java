package com.teamflow.comment;

import com.teamflow.activity.ActivityEventService;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.notification.NotificationService;
import com.teamflow.notification.NotificationType;
import com.teamflow.project.Project;
import com.teamflow.task.Task;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskWatcherService;
import com.teamflow.user.User;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskCommentServiceTest {

    @Mock private TaskCommentRepository commentRepository;
    @Mock private CommentMentionRepository mentionRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private TaskWatcherService watcherService;
    @Mock private ActivityEventService activityEventService;
    @Mock private NotificationService notificationService;

    @InjectMocks private TaskCommentService commentService;

    @Test
    void sanitizesXssAndDeduplicatesMentionReplyAndWatcherNotifications() {
        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID mentionedParentId = UUID.randomUUID();
        UUID watcherId = UUID.randomUUID();
        UUID parentCommentId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        Project proj = Project.builder().workspace(ws).projectKey("ENG").name("Core").build();
        proj.setId(projId);
        User actor = User.builder().email("a@teamflow.dev").fullName("Alice").passwordHash("x").build();
        actor.setId(actorId);
        User mentionedParent = User.builder().email("b@teamflow.dev").fullName("Bob").passwordHash("x").build();
        mentionedParent.setId(mentionedParentId);
        User watcher = User.builder().email("w@teamflow.dev").fullName("Wendy").passwordHash("x").build();
        watcher.setId(watcherId);

        Task task = Task.builder().workspace(ws).project(proj).taskKey("ENG-1").title("Fix API").creator(actor).build();
        task.setId(taskId);

        TaskComment parent = TaskComment.builder()
                .workspace(ws).task(task).author(mentionedParent).body("Parent")
                .build();
        parent.setId(parentCommentId);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        when(authorizationService.requirePermission(wsId, actorId, WorkspacePermission.COMMENT_WRITE))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.MEMBER).build());
        when(commentRepository.findByIdWithDetails(parentCommentId)).thenReturn(Optional.of(parent));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, mentionedParentId))
                .thenReturn(Optional.of(WorkspaceMember.builder().workspace(ws).user(mentionedParent).role(WorkspaceRole.MEMBER).build()));
        when(commentRepository.save(any())).thenAnswer(inv -> {
            TaskComment c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });
        when(mentionRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(watcherService.findActiveWatchers(task)).thenReturn(List.of(actor, mentionedParent, watcher));

        CreateCommentRequest req = new CreateCommentRequest();
        req.setParentCommentId(parentCommentId);
        req.setBody("Hello <script>alert(1)</script>@[Bob](" + mentionedParentId + ") [link](javascript:alert(1))");

        CommentResponse resp = commentService.createComment(taskId, actorId, req);

        assertThat(resp.getBody()).doesNotContain("<script>");
        assertThat(resp.getBody()).contains("blocked:alert(1)");
        assertThat(resp.getMentions()).hasSize(1);

        // Bob should get ONLY USER_MENTIONED (not duplicated by COMMENT_REPLY or TASK_COMMENTED)
        verify(notificationService, times(1)).notifyUser(
                eq(mentionedParent), eq(actor), eq(ws), eq(NotificationType.USER_MENTIONED),
                any(), any(), eq("TASK"), eq(taskId), any(), any());
        verify(notificationService, never()).notifyUser(
                eq(mentionedParent), any(), any(), eq(NotificationType.COMMENT_REPLY),
                any(), any(), any(), any(), any(), any());

        // Wendy watcher should get TASK_COMMENTED; Alice (actor) should never be notified
        verify(notificationService, times(1)).notifyUser(
                eq(watcher), eq(actor), eq(ws), eq(NotificationType.TASK_COMMENTED),
                any(), any(), eq("TASK"), eq(taskId), any(), any());
        verify(notificationService, never()).notifyUser(
                eq(actor), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsMentionOfUserOutsideWorkspace() {
        UUID wsId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        User actor = User.builder().email("a@t.dev").fullName("Alice").passwordHash("x").build();
        actor.setId(actorId);
        Task task = Task.builder().workspace(ws).taskKey("ENG-1").title("T").creator(actor).build();
        task.setId(taskId);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        when(authorizationService.requirePermission(wsId, actorId, WorkspacePermission.COMMENT_WRITE))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.MEMBER).build());
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, outsiderId)).thenReturn(Optional.empty());

        CreateCommentRequest req = new CreateCommentRequest();
        req.setBody("Ping @[Outsider](" + outsiderId + ")");

        assertThatThrownBy(() -> commentService.createComment(taskId, actorId, req))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("active workspace");
    }

    @Test
    void rejectsNestedReplyBeyondOneLevelAndViewerWrites() {
        UUID wsId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID grandParentId = UUID.randomUUID();
        UUID replyId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        User actor = User.builder().email("m@t.dev").fullName("Member").passwordHash("x").build();
        actor.setId(viewerId);
        Task task = Task.builder().workspace(ws).taskKey("ENG-1").title("T").creator(actor).build();
        task.setId(taskId);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        when(authorizationService.requirePermission(wsId, viewerId, WorkspacePermission.COMMENT_WRITE))
                .thenThrow(new AccessDeniedException("VIEWER cannot write comments"));

        CreateCommentRequest viewerReq = new CreateCommentRequest();
        viewerReq.setBody("Hi");
        assertThatThrownBy(() -> commentService.createComment(taskId, viewerId, viewerReq))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsNestedReplyBeyondOneLevel() {
        UUID wsId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID grandParentId = UUID.randomUUID();
        UUID replyId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        User actor = User.builder().email("m@t.dev").fullName("Member").passwordHash("x").build();
        actor.setId(memberId);
        Task task = Task.builder().workspace(ws).taskKey("ENG-1").title("T").creator(actor).build();
        task.setId(taskId);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        when(authorizationService.requirePermission(wsId, memberId, WorkspacePermission.COMMENT_WRITE))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.MEMBER).build());
        TaskComment alreadyReply = TaskComment.builder()
                .workspace(ws).task(task).author(actor).parentCommentId(grandParentId).body("Nested")
                .build();
        alreadyReply.setId(replyId);
        when(commentRepository.findByIdWithDetails(replyId)).thenReturn(Optional.of(alreadyReply));

        CreateCommentRequest nestedReq = new CreateCommentRequest();
        nestedReq.setBody("Reply to reply");
        nestedReq.setParentCommentId(replyId);

        assertThatThrownBy(() -> commentService.createComment(taskId, memberId, nestedReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("One level".toLowerCase());
    }

    @Test
    void enforcesAuthorOnEditAndAllowsModeratorOnDelete() {
        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();
        UUID authorId = UUID.randomUUID();
        UUID otherMemberId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        Project proj = Project.builder().workspace(ws).projectKey("ENG").name("Core").build();
        proj.setId(projId);
        User author = User.builder().email("a@t.dev").fullName("Author").passwordHash("x").build();
        author.setId(authorId);
        User other = User.builder().email("o@t.dev").fullName("Other").passwordHash("x").build();
        other.setId(otherMemberId);
        User admin = User.builder().email("ad@t.dev").fullName("Admin").passwordHash("x").build();
        admin.setId(adminId);

        Task task = Task.builder().workspace(ws).project(proj).taskKey("ENG-1").title("T").creator(author).build();
        task.setId(taskId);

        TaskComment comment = TaskComment.builder().workspace(ws).task(task).author(author).body("Orig").build();
        comment.setId(commentId);

        when(commentRepository.findByIdWithDetails(commentId)).thenReturn(Optional.of(comment));
        when(authorizationService.requirePermission(wsId, otherMemberId, WorkspacePermission.COMMENT_WRITE))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(other).role(WorkspaceRole.MEMBER).build());

        UpdateCommentRequest upd = new UpdateCommentRequest();
        upd.setBody("Hacked");
        assertThatThrownBy(() -> commentService.updateComment(commentId, otherMemberId, upd))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("author");

        // Admin moderator can delete another member's comment
        when(authorizationService.requireMembership(wsId, adminId))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(admin).role(WorkspaceRole.ADMIN).build());
        commentService.deleteComment(commentId, adminId);
        verify(commentRepository).delete(comment);
        verify(activityEventService).record(eq(ws), eq(projId), eq(taskId), eq(admin),
                eq("COMMENT_DELETED"), eq("TASK"), eq(taskId), any(), any());
    }
}
