package com.teamflow.task;

import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.user.User;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Manages task watcher subscriptions with strict workspace membership checks.
 */
@Service
@RequiredArgsConstructor
public class TaskWatcherService {

    private final TaskWatcherRepository watcherRepository;
    private final TaskRepository taskRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final WorkspaceAuthorizationService authorizationService;

    @Transactional(readOnly = true)
    public List<WatcherResponse> listWatchers(UUID taskId, UUID actorUserId) {
        Task task = findTask(taskId);
        UUID workspaceId = task.getWorkspace().getId();
        authorizationService.requirePermission(workspaceId, actorUserId, WorkspacePermission.WORKSPACE_READ);
        return watcherRepository.findActiveByTaskIdAndWorkspaceId(taskId, workspaceId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public List<WatcherResponse> followTask(UUID taskId, UUID actorUserId) {
        Task task = findTask(taskId);
        UUID workspaceId = task.getWorkspace().getId();
        WorkspaceMember member = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.WORKSPACE_READ);

        autoFollow(task, member.getUser());
        return watcherRepository.findActiveByTaskIdAndWorkspaceId(taskId, workspaceId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void unfollowTask(UUID taskId, UUID actorUserId) {
        Task task = findTask(taskId);
        authorizationService.requirePermission(
                task.getWorkspace().getId(), actorUserId, WorkspacePermission.WORKSPACE_READ);
        watcherRepository.deleteByTaskIdAndUserId(taskId, actorUserId);
    }

    @Transactional
    public void autoFollow(Task task, User user) {
        if (task == null || user == null) {
            return;
        }
        UUID workspaceId = task.getWorkspace().getId();
        if (!workspaceMemberRepository.existsByWorkspaceIdAndUserId(workspaceId, user.getId())) {
            return;
        }
        if (watcherRepository.existsByIdTaskIdAndIdUserId(task.getId(), user.getId())) {
            return;
        }
        TaskWatcher watcher = TaskWatcher.builder()
                .id(new TaskWatcherId(task.getId(), user.getId()))
                .task(task)
                .workspace(task.getWorkspace())
                .user(user)
                .build();
        watcherRepository.save(watcher);
    }

    @Transactional(readOnly = true)
    public List<User> findActiveWatchers(Task task) {
        return watcherRepository
                .findActiveByTaskIdAndWorkspaceId(task.getId(), task.getWorkspace().getId())
                .stream()
                .map(TaskWatcher::getUser)
                .toList();
    }

    @Transactional
    public void revokeForWorkspaceMember(UUID workspaceId, UUID userId) {
        watcherRepository.deleteAllByWorkspaceIdAndUserId(workspaceId, userId);
    }

    private Task findTask(UUID taskId) {
        return taskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
    }

    private WatcherResponse toResponse(TaskWatcher w) {
        return WatcherResponse.builder()
                .userId(w.getUser().getId())
                .fullName(w.getUser().getFullName())
                .email(w.getUser().getEmail())
                .avatarUrl(w.getUser().getAvatarUrl())
                .subscribedAt(w.getCreatedAt())
                .build();
    }
}
