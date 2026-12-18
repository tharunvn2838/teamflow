package com.teamflow.comment;

import com.teamflow.activity.ActivityEventService;
import com.teamflow.common.dto.PageResponse;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskCommentServiceCoverageTest {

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
    void listsThreadedCommentsWithRepliesAndMentionsAndHandlesEmptyPage() {
        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        Project proj = Project.builder().workspace(ws).projectKey("ENG").name("Core").build();
        proj.setId(projId);
        User actor = User.builder().email("a@teamflow.dev").fullName("Alice").passwordHash("h").build();
        actor.setId(actorId);
        Task task = Task.builder().workspace(ws).project(proj).taskKey("ENG-1").title("T").creator(actor).build();
        task.setId(taskId);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));

        // Empty page branch
        when(commentRepository.findTopLevelByTaskId(eq(taskId), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        PageResponse<CommentResponse> emptyRes = commentService.listComments(taskId, actorId, -1, 500);
        assertThat(emptyRes.getItems()).isEmpty();

        // Populated page with 1 parent + 1 reply + mention
        TaskComment parent = TaskComment.builder().workspace(ws).task(task).author(actor).body("Root").build();
        UUID parentId = UUID.randomUUID();
        parent.setId(parentId);
        TaskComment reply = TaskComment.builder()
                .workspace(ws).task(task).author(actor).parentCommentId(parentId).body("Child").build();
        UUID replyId = UUID.randomUUID();
        reply.setId(replyId);
        CommentMention cm = CommentMention.builder()
                .id(new CommentMentionId(replyId, actorId))
                .comment(reply).workspace(ws).mentionedUser(actor).build();

        when(commentRepository.findTopLevelByTaskId(eq(taskId), any()))
                .thenReturn(new PageImpl<>(List.of(parent), PageRequest.of(0, 10), 1));
        when(commentRepository.findRepliesByParentIds(List.of(parentId))).thenReturn(List.of(reply));
        when(mentionRepository.findAllByCommentIdIn(List.of(parentId, replyId))).thenReturn(List.of(cm));

        PageResponse<CommentResponse> populated = commentService.listComments(taskId, actorId, 0, 10);
        assertThat(populated.getItems()).hasSize(1);
        assertThat(populated.getItems().get(0).getReplies()).hasSize(1);
        assertThat(populated.getItems().get(0).getReplies().get(0).getMentions()).hasSize(1);
    }

    @Test
    void enforcesReplyDepthMentionWorkspaceIsolationEditAndDeleteModeration() {
        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID otherTaskId = UUID.randomUUID();
        UUID authorId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID newMentionId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        Project proj = Project.builder().workspace(ws).projectKey("ENG").name("Core").build();
        proj.setId(projId);
        User author = User.builder().email("a@teamflow.dev").fullName("Author").passwordHash("h").build();
        author.setId(authorId);
        User admin = User.builder().email("adm@teamflow.dev").fullName("Admin").passwordHash("h").build();
        admin.setId(adminId);
        User viewer = User.builder().email("v@teamflow.dev").fullName("Viewer").passwordHash("h").build();
        viewer.setId(viewerId);
        User newMention = User.builder().email("n@teamflow.dev").fullName("Nina").passwordHash("h").build();
        newMention.setId(newMentionId);

        Task task = Task.builder().workspace(ws).project(proj).taskKey("ENG-1").title("T").creator(author).build();
        task.setId(taskId);
        Task otherTask = Task.builder().workspace(ws).project(proj).taskKey("ENG-2").title("Other").creator(author).build();
        otherTask.setId(otherTaskId);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        when(authorizationService.requirePermission(wsId, authorId, WorkspacePermission.COMMENT_WRITE))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(author).role(WorkspaceRole.MEMBER).build());

        // Parent comment from another task rejected
        UUID wrongParentId = UUID.randomUUID();
        TaskComment wrongParent = TaskComment.builder().workspace(ws).task(otherTask).author(author).body("X").build();
        wrongParent.setId(wrongParentId);
        when(commentRepository.findByIdWithDetails(wrongParentId)).thenReturn(Optional.of(wrongParent));
        CreateCommentRequest wrongParentReq = new CreateCommentRequest();
        wrongParentReq.setParentCommentId(wrongParentId);
        wrongParentReq.setBody("Reply");
        assertThatThrownBy(() -> commentService.createComment(taskId, authorId, wrongParentReq))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("INVALID_PARENT_COMMENT");

        // Nested reply depth > 1 rejected
        UUID nestedParentId = UUID.randomUUID();
        TaskComment nestedParent = TaskComment.builder()
                .workspace(ws).task(task).author(author).parentCommentId(UUID.randomUUID()).body("Nested").build();
        nestedParent.setId(nestedParentId);
        when(commentRepository.findByIdWithDetails(nestedParentId)).thenReturn(Optional.of(nestedParent));
        CreateCommentRequest depthReq = new CreateCommentRequest();
        depthReq.setParentCommentId(nestedParentId);
        depthReq.setBody("Too deep");
        assertThatThrownBy(() -> commentService.createComment(taskId, authorId, depthReq))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("THREAD_DEPTH_EXCEEDED");

        // Mention of non-workspace member rejected
        UUID outsiderId = UUID.randomUUID();
        CreateCommentRequest outsiderReq = new CreateCommentRequest();
        outsiderReq.setBody("Hello @[Outsider](" + outsiderId + ")");
        assertThatThrownBy(() -> commentService.createComment(taskId, authorId, outsiderReq))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("INVALID_MENTION");

        // Update comment: non-author rejected, author updates and notifies newly added mention
        UUID commentId = UUID.randomUUID();
        TaskComment comment = TaskComment.builder().workspace(ws).task(task).author(author).body("Initial").build();
        comment.setId(commentId);
        when(commentRepository.findByIdWithDetails(commentId)).thenReturn(Optional.of(comment));
        when(authorizationService.requirePermission(wsId, adminId, WorkspacePermission.COMMENT_WRITE))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(admin).role(WorkspaceRole.ADMIN).build());

        UpdateCommentRequest updateReq = new UpdateCommentRequest();
        updateReq.setBody("Edited ping @[Nina](" + newMentionId + ")");
        assertThatThrownBy(() -> commentService.updateComment(commentId, adminId, updateReq))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.FORBIDDEN);

        when(mentionRepository.findAllByCommentIdIn(List.of(commentId))).thenReturn(List.of());
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, newMentionId))
                .thenReturn(Optional.of(WorkspaceMember.builder().workspace(ws).user(newMention).role(WorkspaceRole.MEMBER).build()));
        when(commentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mentionRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(commentRepository.findRepliesByParentIds(List.of(commentId))).thenReturn(List.of());

        CommentResponse updated = commentService.updateComment(commentId, authorId, updateReq);
        assertThat(updated.isEdited()).isTrue();
        verify(notificationService).notifyUser(
                eq(newMention), eq(author), eq(ws), eq(NotificationType.USER_MENTIONED),
                any(), any(), eq("TASK"), eq(taskId), any(), eq("mention-edit:" + commentId + ":" + newMentionId));

        // Delete comment: viewer rejected, admin moderator allowed
        when(authorizationService.requireMembership(wsId, viewerId))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(viewer).role(WorkspaceRole.VIEWER).build());
        assertThatThrownBy(() -> commentService.deleteComment(commentId, viewerId))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("COMMENT_DELETE_FORBIDDEN");

        when(authorizationService.requireMembership(wsId, adminId))
                .thenReturn(WorkspaceMember.builder().workspace(ws).user(admin).role(WorkspaceRole.ADMIN).build());
        commentService.deleteComment(commentId, adminId);
        verify(commentRepository).delete(comment);
        verify(activityEventService).record(eq(ws), eq(projId), eq(taskId), eq(admin), eq("COMMENT_DELETED"), any(), any(), any(), any());
    }
}
