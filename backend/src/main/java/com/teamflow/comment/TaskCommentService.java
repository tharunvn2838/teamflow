package com.teamflow.comment;

import com.teamflow.activity.ActivityEventService;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.notification.NotificationService;
import com.teamflow.notification.NotificationType;
import com.teamflow.task.Task;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskWatcherService;
import com.teamflow.user.User;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles threaded task comments, mention validation, XSS sanitization,
 * moderation, watcher auto-follow, activity events, and notifications.
 */
@Service
@RequiredArgsConstructor
public class TaskCommentService {

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private final TaskCommentRepository commentRepository;
    private final CommentMentionRepository mentionRepository;
    private final TaskRepository taskRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final TaskWatcherService watcherService;
    private final ActivityEventService activityEventService;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public PageResponse<CommentResponse> listComments(
            UUID taskId, UUID actorUserId, Integer page, Integer size) {
        Task task = findTask(taskId);
        authorizationService.requirePermission(
                task.getWorkspace().getId(), actorUserId, WorkspacePermission.WORKSPACE_READ);

        int safePage = page != null && page >= 0 ? page : 0;
        int safeSize = size != null && size > 0 ? Math.min(size, MAX_SIZE) : DEFAULT_SIZE;
        Pageable pageable = PageRequest.of(safePage, safeSize);

        Page<TaskComment> parentsPage = commentRepository.findTopLevelByTaskId(taskId, pageable);
        List<TaskComment> parents = parentsPage.getContent();

        if (parents.isEmpty()) {
            return PageResponse.from(parentsPage.map(c -> toResponse(c, List.of(), List.of())));
        }

        List<UUID> parentIds = parents.stream().map(TaskComment::getId).toList();
        List<TaskComment> replies = commentRepository.findRepliesByParentIds(parentIds);

        List<UUID> allCommentIds = new ArrayList<>(parentIds);
        replies.forEach(r -> allCommentIds.add(r.getId()));

        Map<UUID, List<CommentMentionResponse>> mentionsMap = new HashMap<>();
        for (CommentMention cm : mentionRepository.findAllByCommentIdIn(allCommentIds)) {
            mentionsMap.computeIfAbsent(cm.getComment().getId(), ignored -> new ArrayList<>())
                    .add(CommentMentionResponse.builder()
                            .userId(cm.getMentionedUser().getId())
                            .fullName(cm.getMentionedUser().getFullName())
                            .email(cm.getMentionedUser().getEmail())
                            .build());
        }

        Map<UUID, List<CommentResponse>> repliesByParent = new HashMap<>();
        for (TaskComment reply : replies) {
            List<CommentMentionResponse> rMentions = mentionsMap.getOrDefault(reply.getId(), List.of());
            repliesByParent.computeIfAbsent(reply.getParentCommentId(), ignored -> new ArrayList<>())
                    .add(toResponse(reply, rMentions, List.of()));
        }

        return PageResponse.from(parentsPage.map(parent -> toResponse(
                parent,
                mentionsMap.getOrDefault(parent.getId(), List.of()),
                repliesByParent.getOrDefault(parent.getId(), List.of())
        )));
    }

    @Transactional
    public CommentResponse createComment(UUID taskId, UUID actorUserId, CreateCommentRequest request) {
        Task task = findTask(taskId);
        Workspace workspace = task.getWorkspace();
        WorkspaceMember actorMember = authorizationService.requirePermission(
                workspace.getId(), actorUserId, WorkspacePermission.COMMENT_WRITE);
        User actor = actorMember.getUser();

        TaskComment parent = null;
        if (request.getParentCommentId() != null) {
            parent = commentRepository.findByIdWithDetails(request.getParentCommentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent comment not found"));
            if (!parent.getTask().getId().equals(taskId)) {
                throw new BusinessException(
                        "Parent comment does not belong to this task",
                        HttpStatus.BAD_REQUEST,
                        "INVALID_PARENT_COMMENT");
            }
            if (parent.getParentCommentId() != null) {
                throw new BusinessException(
                        "Only one level of threaded replies is supported",
                        HttpStatus.BAD_REQUEST,
                        "THREAD_DEPTH_EXCEEDED");
            }
        }

        String sanitizedBody = MentionSanitizer.sanitizeBody(request.getBody());
        Set<UUID> mentionUserIds = MentionSanitizer.extractMentionedUserIds(
                sanitizedBody, request.getMentionedUserIds());
        List<User> mentionedUsers = resolveWorkspaceMembers(workspace.getId(), mentionUserIds);

        TaskComment saved = commentRepository.save(TaskComment.builder()
                .workspace(workspace)
                .task(task)
                .author(actor)
                .parentCommentId(parent != null ? parent.getId() : null)
                .body(sanitizedBody)
                .build());

        List<CommentMention> savedMentions = persistMentions(saved, workspace, mentionedUsers);
        watcherService.autoFollow(task, actor);

        String actionUrl = "/projects/" + task.getProject().getId() + "?task=" + task.getId();
        Set<UUID> alreadyNotified = new HashSet<>();

        // 1. Mention notifications (highest specificity)
        for (User mentioned : mentionedUsers) {
            if (mentioned.getId().equals(actor.getId())) {
                continue;
            }
            alreadyNotified.add(mentioned.getId());
            notificationService.notifyUser(
                    mentioned,
                    actor,
                    workspace,
                    NotificationType.USER_MENTIONED,
                    actor.getFullName() + " mentioned you on " + task.getTaskKey(),
                    buildSnippet(sanitizedBody),
                    "TASK",
                    task.getId(),
                    actionUrl,
                    "mention:" + saved.getId() + ":" + mentioned.getId());
        }

        // 2. Reply notification to parent author (if not already mentioned or self)
        if (parent != null) {
            User parentAuthor = parent.getAuthor();
            if (!parentAuthor.getId().equals(actor.getId())
                    && !alreadyNotified.contains(parentAuthor.getId())
                    && workspaceMemberRepository.existsByWorkspaceIdAndUserId(
                            workspace.getId(), parentAuthor.getId())) {
                alreadyNotified.add(parentAuthor.getId());
                notificationService.notifyUser(
                        parentAuthor,
                        actor,
                        workspace,
                        NotificationType.COMMENT_REPLY,
                        actor.getFullName() + " replied to your comment on " + task.getTaskKey(),
                        buildSnippet(sanitizedBody),
                        "TASK",
                        task.getId(),
                        actionUrl,
                        "reply:" + saved.getId() + ":" + parentAuthor.getId());
            }
        }

        // 3. Task watcher notifications (excluding actor, mentions, and reply recipient)
        for (User watcher : watcherService.findActiveWatchers(task)) {
            if (watcher.getId().equals(actor.getId()) || alreadyNotified.contains(watcher.getId())) {
                continue;
            }
            alreadyNotified.add(watcher.getId());
            notificationService.notifyUser(
                    watcher,
                    actor,
                    workspace,
                    NotificationType.TASK_COMMENTED,
                    "New comment on " + task.getTaskKey() + ": " + task.getTitle(),
                    actor.getFullName() + ": " + buildSnippet(sanitizedBody),
                    "TASK",
                    task.getId(),
                    actionUrl,
                    "comment:" + saved.getId() + ":" + watcher.getId());
        }

        activityEventService.record(
                workspace,
                task.getProject().getId(),
                task.getId(),
                actor,
                parent != null ? "COMMENT_REPLIED" : "COMMENT_ADDED",
                "COMMENT",
                saved.getId(),
                actor.getFullName() + (parent != null ? " replied to a comment on " : " commented on ") + task.getTaskKey(),
                Map.of("taskKey", task.getTaskKey(), "commentId", saved.getId().toString()));

        return toResponse(saved, toMentionResponses(savedMentions), List.of());
    }

    @Transactional
    public CommentResponse updateComment(UUID commentId, UUID actorUserId, UpdateCommentRequest request) {
        TaskComment comment = commentRepository.findByIdWithDetails(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));
        Workspace workspace = comment.getWorkspace();

        WorkspaceMember actorMember = authorizationService.requirePermission(
                workspace.getId(), actorUserId, WorkspacePermission.COMMENT_WRITE);
        if (!comment.getAuthor().getId().equals(actorUserId)) {
            throw new BusinessException(
                    "Only the comment author can edit this comment",
                    HttpStatus.FORBIDDEN,
                    "COMMENT_EDIT_FORBIDDEN");
        }

        Set<UUID> existingMentionIds = mentionRepository.findAllByCommentIdIn(List.of(commentId))
                .stream()
                .map(cm -> cm.getMentionedUser().getId())
                .collect(java.util.stream.Collectors.toSet());

        String sanitizedBody = MentionSanitizer.sanitizeBody(request.getBody());
        Set<UUID> newMentionIds = MentionSanitizer.extractMentionedUserIds(
                sanitizedBody, request.getMentionedUserIds());
        List<User> mentionedUsers = resolveWorkspaceMembers(workspace.getId(), newMentionIds);

        comment.setBody(sanitizedBody);
        comment.setEdited(true);
        comment.setEditedAt(Instant.now());
        TaskComment saved = commentRepository.save(comment);

        mentionRepository.deleteAllByCommentId(commentId);
        mentionRepository.flush();
        List<CommentMention> savedMentions = persistMentions(saved, workspace, mentionedUsers);

        User actor = actorMember.getUser();
        Task task = comment.getTask();
        String actionUrl = "/projects/" + task.getProject().getId() + "?task=" + task.getId();
        for (User mentioned : mentionedUsers) {
            if (!existingMentionIds.contains(mentioned.getId()) && !mentioned.getId().equals(actor.getId())) {
                notificationService.notifyUser(
                        mentioned,
                        actor,
                        workspace,
                        NotificationType.USER_MENTIONED,
                        actor.getFullName() + " mentioned you on " + task.getTaskKey(),
                        buildSnippet(sanitizedBody),
                        "TASK",
                        task.getId(),
                        actionUrl,
                        "mention-edit:" + saved.getId() + ":" + mentioned.getId());
            }
        }

        List<CommentResponse> replies = comment.getParentCommentId() == null
                ? commentRepository.findRepliesByParentIds(List.of(saved.getId())).stream()
                        .map(r -> toResponse(r, List.of(), List.of()))
                        .toList()
                : List.of();

        return toResponse(saved, toMentionResponses(savedMentions), replies);
    }

    @Transactional
    public void deleteComment(UUID commentId, UUID actorUserId) {
        TaskComment comment = commentRepository.findByIdWithDetails(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));
        Workspace workspace = comment.getWorkspace();
        WorkspaceMember actorMember = authorizationService.requireMembership(workspace.getId(), actorUserId);

        boolean isAuthor = comment.getAuthor().getId().equals(actorUserId);
        boolean canWrite = WorkspacePermission.COMMENT_WRITE.isGrantedTo(actorMember.getRole());
        boolean canModerate = WorkspacePermission.COMMENT_MODERATE.isGrantedTo(actorMember.getRole());

        if (!(isAuthor && canWrite) && !canModerate) {
            throw new BusinessException(
                    "You do not have permission to delete this comment",
                    HttpStatus.FORBIDDEN,
                    "COMMENT_DELETE_FORBIDDEN");
        }

        Task task = comment.getTask();
        commentRepository.delete(comment);

        activityEventService.record(
                workspace,
                task.getProject().getId(),
                task.getId(),
                actorMember.getUser(),
                "COMMENT_DELETED",
                "TASK",
                task.getId(),
                actorMember.getUser().getFullName() + " deleted a comment on " + task.getTaskKey(),
                Map.of("taskKey", task.getTaskKey()));
    }

    private List<User> resolveWorkspaceMembers(UUID workspaceId, Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, User> memberUsers = new LinkedHashMap<>();
        for (UUID uid : userIds) {
            WorkspaceMember wm = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspaceId, uid)
                    .orElseThrow(() -> new BusinessException(
                            "Mentioned user must belong to the active workspace",
                            HttpStatus.BAD_REQUEST,
                            "INVALID_MENTION"));
            memberUsers.put(uid, wm.getUser());
        }
        return new ArrayList<>(memberUsers.values());
    }

    private List<CommentMention> persistMentions(
            TaskComment comment, Workspace workspace, List<User> mentionedUsers) {
        if (mentionedUsers.isEmpty()) {
            return List.of();
        }
        List<CommentMention> toSave = mentionedUsers.stream()
                .map(u -> CommentMention.builder()
                        .id(new CommentMentionId(comment.getId(), u.getId()))
                        .comment(comment)
                        .workspace(workspace)
                        .mentionedUser(u)
                        .build())
                .toList();
        return mentionRepository.saveAll(toSave);
    }

    private Task findTask(UUID taskId) {
        return taskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
    }

    private List<CommentMentionResponse> toMentionResponses(List<CommentMention> mentions) {
        return mentions.stream()
                .map(m -> CommentMentionResponse.builder()
                        .userId(m.getMentionedUser().getId())
                        .fullName(m.getMentionedUser().getFullName())
                        .email(m.getMentionedUser().getEmail())
                        .build())
                .toList();
    }

    private CommentResponse toResponse(
            TaskComment c,
            List<CommentMentionResponse> mentions,
            List<CommentResponse> replies) {
        return CommentResponse.builder()
                .id(c.getId())
                .taskId(c.getTask().getId())
                .workspaceId(c.getWorkspace().getId())
                .parentCommentId(c.getParentCommentId())
                .authorId(c.getAuthor().getId())
                .authorName(c.getAuthor().getFullName())
                .authorAvatarUrl(c.getAuthor().getAvatarUrl())
                .body(c.getBody())
                .edited(c.isEdited())
                .editedAt(c.getEditedAt())
                .version(c.getVersion())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .mentions(mentions)
                .replies(replies)
                .build();
    }

    private String buildSnippet(String body) {
        String plain = body.replaceAll("@\\[([^\\]]+)\\]\\([0-9a-fA-F-]{36}\\)", "@$1").trim();
        return plain.length() > 140 ? plain.substring(0, 137) + "..." : plain;
    }
}
