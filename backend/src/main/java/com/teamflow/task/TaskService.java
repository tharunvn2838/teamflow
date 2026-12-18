package com.teamflow.task;

import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.notification.CollaborationNotifier;
import com.teamflow.project.Project;
import com.teamflow.project.ProjectRepository;
import com.teamflow.project.ProjectStatus;
import com.teamflow.user.User;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Core task management, assignment validation, label binding, search, filtering, and pagination.
 */
@Service
@RequiredArgsConstructor
public class TaskService {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final LabelRepository labelRepository;
    private final TaskLabelRepository taskLabelRepository;
    private final SubtaskRepository subtaskRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final WorkspaceAuthorizationService authorizationService;

    @Autowired(required = false)
    private CollaborationNotifier collaborationNotifier;

    @Transactional
    public TaskResponse createTask(
            UUID projectId, UUID actorUserId, CreateTaskRequest request) {
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        UUID workspaceId = project.getWorkspace().getId();
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.TASK_WRITE);

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new BusinessException(
                    "Cannot create tasks inside an archived project",
                    HttpStatus.BAD_REQUEST,
                    "PROJECT_ARCHIVED");
        }

        User assignee = resolveWorkspaceAssignee(workspaceId, request.getAssigneeId());
        List<Label> labels = resolveWorkspaceLabels(workspaceId, request.getLabelIds());

        int taskNumber = project.getNextTaskNumber();
        project.setNextTaskNumber(taskNumber + 1);
        projectRepository.save(project);

        TaskStatus status = request.getStatus() != null ? request.getStatus() : TaskStatus.TODO;
        TaskPriority priority = request.getPriority() != null ? request.getPriority() : TaskPriority.MEDIUM;

        Task task = Task.builder()
                .workspace(actor.getWorkspace())
                .project(project)
                .taskKey(project.getProjectKey() + "-" + taskNumber)
                .title(request.getTitle().trim())
                .description(trimToNull(request.getDescription()))
                .status(status)
                .priority(priority)
                .priorityRank(priority.getRank())
                .creator(actor.getUser())
                .assignee(assignee)
                .dueDate(request.getDueDate())
                .estimatedMinutes(request.getEstimatedMinutes())
                .position(taskNumber * 1000.0)
                .completedAt(status == TaskStatus.DONE ? Instant.now() : null)
                .build();

        Task saved = taskRepository.save(task);
        bindLabels(saved, actor.getWorkspace(), labels);
        if (collaborationNotifier != null) {
            collaborationNotifier.onTaskCreated(saved, actor.getUser());
        }

        return toResponse(
                saved,
                labels.stream().map(LabelService::toResponse).toList(),
                0L,
                0L);
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> listProjectTasks(
            UUID projectId,
            UUID userId,
            String search,
            TaskStatus status,
            TaskPriority priority,
            UUID assigneeId,
            Boolean unassignedOnly,
            LocalDate dueFrom,
            LocalDate dueTo,
            List<UUID> labelIds,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        Project project = projectRepository.findByIdWithWorkspace(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        UUID workspaceId = project.getWorkspace().getId();
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);

        return executeSearch(
                workspaceId,
                projectId,
                search,
                status,
                priority,
                assigneeId,
                unassignedOnly,
                dueFrom,
                dueTo,
                labelIds,
                page,
                size,
                sortBy,
                sortDir);
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> listWorkspaceTasks(
            UUID workspaceId,
            UUID userId,
            UUID projectId,
            String search,
            TaskStatus status,
            TaskPriority priority,
            UUID assigneeId,
            Boolean unassignedOnly,
            LocalDate dueFrom,
            LocalDate dueTo,
            List<UUID> labelIds,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);

        return executeSearch(
                workspaceId,
                projectId,
                search,
                status,
                priority,
                assigneeId,
                unassignedOnly,
                dueFrom,
                dueTo,
                labelIds,
                page,
                size,
                sortBy,
                sortDir);
    }

    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> listAssignedToMe(
            UUID userId,
            UUID workspaceId,
            String search,
            TaskStatus status,
            TaskPriority priority,
            LocalDate dueFrom,
            LocalDate dueTo,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        if (workspaceId != null) {
            authorizationService.requirePermission(
                    workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        }

        List<UUID> allowedWorkspaceIds = workspaceId != null
                ? List.of(workspaceId)
                : workspaceMemberRepository.findAllByUserIdWithWorkspace(userId).stream()
                        .map(m -> m.getWorkspace().getId())
                        .toList();

        if (allowedWorkspaceIds.isEmpty()) {
            return PageResponse.<TaskResponse>builder()
                    .items(List.of())
                    .page(Math.max(0, page))
                    .size(clampPageSize(size))
                    .totalElements(0L)
                    .totalPages(0)
                    .first(true)
                    .last(true)
                    .build();
        }

        Specification<Task> baseSpec = TaskSpecifications.filterTasks(
                workspaceId,
                null,
                search,
                status,
                priority,
                userId,
                false,
                dueFrom,
                dueTo,
                null);

        Specification<Task> membershipSpec = (root, query, cb) ->
                root.get("workspace").get("id").in(allowedWorkspaceIds);

        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        Page<Task> resultPage = taskRepository.findAll(baseSpec.and(membershipSpec), pageable);
        return mapTaskPage(resultPage);
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(UUID taskId, UUID userId) {
        Task task = findTaskWithAccess(taskId, userId, WorkspacePermission.WORKSPACE_READ);
        return enrichSingleTask(task);
    }

    @Transactional
    public TaskResponse updateTask(
            UUID taskId, UUID actorUserId, UpdateTaskRequest request) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);

        if (request.getVersion() != null && !request.getVersion().equals(task.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Task.class, taskId);
        }

        UUID workspaceId = task.getWorkspace().getId();
        User prevAssignee = task.getAssignee();
        TaskStatus prevStatus = task.getStatus();
        TaskPriority prevPriority = task.getPriority();
        LocalDate prevDueDate = task.getDueDate();

        User assignee = resolveWorkspaceAssignee(workspaceId, request.getAssigneeId());

        task.setTitle(request.getTitle().trim());
        task.setDescription(trimToNull(request.getDescription()));
        applyStatusTransition(task, request.getStatus());
        task.setPriority(request.getPriority());
        task.setPriorityRank(request.getPriority().getRank());
        task.setAssignee(assignee);
        task.setDueDate(request.getDueDate());
        task.setEstimatedMinutes(request.getEstimatedMinutes());

        if (request.getLabelIds() != null) {
            List<Label> labels = resolveWorkspaceLabels(workspaceId, request.getLabelIds());
            taskLabelRepository.deleteAllByTaskId(taskId);
            taskLabelRepository.flush();
            bindLabels(task, task.getWorkspace(), labels);
        }

        Task saved = taskRepository.save(task);
        if (collaborationNotifier != null) {
            User actor = resolveActorUser(workspaceId, actorUserId);
            if (actor != null) {
                collaborationNotifier.onTaskUpdated(
                        saved, actor, prevAssignee, prevStatus, prevPriority, prevDueDate);
            }
        }
        return enrichSingleTask(saved);
    }

    @Transactional
    public TaskResponse updateTaskStatus(
            UUID taskId, UUID actorUserId, UpdateTaskStatusRequest request) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        TaskStatus prevStatus = task.getStatus();
        applyStatusTransition(task, request.getStatus());
        Task saved = taskRepository.save(task);
        if (collaborationNotifier != null) {
            User actor = resolveActorUser(saved.getWorkspace().getId(), actorUserId);
            if (actor != null) {
                collaborationNotifier.onTaskUpdated(
                        saved, actor, saved.getAssignee(), prevStatus, saved.getPriority(), saved.getDueDate());
            }
        }
        return enrichSingleTask(saved);
    }

    @Transactional
    public TaskResponse moveTask(
            UUID taskId, UUID actorUserId, MoveTaskRequest request) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);

        if (request.getVersion() != null && !request.getVersion().equals(task.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Task.class, taskId);
        }

        // Acquire pessimistic lock on the parent project to serialize concurrent column moves cleanly.
        projectRepository.findByIdForUpdate(task.getProject().getId());

        List<Task> siblings = taskRepository.findColumnSiblingsForMove(
                task.getProject().getId(), request.getTargetStatus(), taskId);

        int idx = Math.max(0, Math.min(request.getTargetIndex(), siblings.size()));
        double newPosition;

        if (siblings.isEmpty()) {
            newPosition = 1000.0;
        } else if (idx == 0) {
            double firstPos = siblings.get(0).getPosition();
            if (firstPos > 1.0) {
                newPosition = firstPos / 2.0;
            } else {
                newPosition = resequenceAndInsert(siblings, task, 0);
            }
        } else if (idx == siblings.size()) {
            newPosition = siblings.get(siblings.size() - 1).getPosition() + 1000.0;
        } else {
            double before = siblings.get(idx - 1).getPosition();
            double after = siblings.get(idx).getPosition();
            if (after - before > 1e-4) {
                newPosition = (before + after) / 2.0;
            } else {
                newPosition = resequenceAndInsert(siblings, task, idx);
            }
        }

        TaskStatus prevStatus = task.getStatus();
        applyStatusTransition(task, request.getTargetStatus());
        task.setPosition(newPosition);
        Task saved = taskRepository.save(task);
        if (collaborationNotifier != null) {
            User actor = resolveActorUser(saved.getWorkspace().getId(), actorUserId);
            if (actor != null) {
                collaborationNotifier.onTaskUpdated(
                        saved, actor, saved.getAssignee(), prevStatus, saved.getPriority(), saved.getDueDate());
            }
        }
        return enrichSingleTask(saved);
    }

    private double resequenceAndInsert(List<Task> siblings, Task movingTask, int targetIndex) {
        List<Task> ordered = new java.util.ArrayList<>(siblings);
        ordered.add(targetIndex, movingTask);
        double assignedPos = 1000.0;
        for (int i = 0; i < ordered.size(); i++) {
            double pos = (i + 1) * 1000.0;
            Task item = ordered.get(i);
            item.setPosition(pos);
            if (item == movingTask) {
                assignedPos = pos;
            }
        }
        taskRepository.saveAll(siblings);
        return assignedPos;
    }

    @Transactional
    public TaskResponse updateTaskAssignee(
            UUID taskId, UUID actorUserId, UpdateTaskAssigneeRequest request) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        User prevAssignee = task.getAssignee();
        User assignee = resolveWorkspaceAssignee(task.getWorkspace().getId(), request.getAssigneeId());
        task.setAssignee(assignee);
        Task saved = taskRepository.save(task);
        if (collaborationNotifier != null) {
            User actor = resolveActorUser(saved.getWorkspace().getId(), actorUserId);
            if (actor != null) {
                collaborationNotifier.onTaskUpdated(
                        saved, actor, prevAssignee, saved.getStatus(), saved.getPriority(), saved.getDueDate());
            }
        }
        return enrichSingleTask(saved);
    }

    @Transactional
    public TaskResponse updateTaskDueDate(
            UUID taskId, UUID actorUserId, UpdateTaskDueDateRequest request) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        if (request.getVersion() != null && !request.getVersion().equals(task.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Task.class, taskId);
        }
        LocalDate prevDueDate = task.getDueDate();
        task.setDueDate(request.getDueDate());
        Task saved = taskRepository.save(task);
        if (collaborationNotifier != null) {
            User actor = resolveActorUser(saved.getWorkspace().getId(), actorUserId);
            if (actor != null) {
                collaborationNotifier.onTaskUpdated(
                        saved, actor, saved.getAssignee(), saved.getStatus(), saved.getPriority(), prevDueDate);
            }
        }
        return enrichSingleTask(saved);
    }

    @Transactional
    public TaskResponse attachLabel(UUID taskId, UUID labelId, UUID actorUserId) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        UUID workspaceId = task.getWorkspace().getId();
        Label label = labelRepository.findByIdAndWorkspaceId(labelId, workspaceId)
                .orElseThrow(() -> new BusinessException(
                        "Label not found in this workspace",
                        HttpStatus.BAD_REQUEST,
                        "INVALID_LABEL"));

        TaskLabelId id = new TaskLabelId(taskId, labelId);
        if (!taskLabelRepository.existsById(id)) {
            taskLabelRepository.save(TaskLabel.builder()
                    .id(id)
                    .task(task)
                    .label(label)
                    .workspace(task.getWorkspace())
                    .build());
            if (collaborationNotifier != null) {
                User actor = resolveActorUser(workspaceId, actorUserId);
                if (actor != null) {
                    collaborationNotifier.onLabelChange(task, actor, true, label.getName());
                }
            }
        }
        return enrichSingleTask(task);
    }

    @Transactional
    public TaskResponse detachLabel(UUID taskId, UUID labelId, UUID actorUserId) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        taskLabelRepository.deleteByTaskIdAndLabelId(taskId, labelId);
        if (collaborationNotifier != null) {
            User actor = resolveActorUser(task.getWorkspace().getId(), actorUserId);
            labelRepository.findByIdAndWorkspaceId(labelId, task.getWorkspace().getId())
                    .ifPresent(lbl -> {
                        if (actor != null) {
                            collaborationNotifier.onLabelChange(task, actor, false, lbl.getName());
                        }
                    });
        }
        Task refreshed = taskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        return enrichSingleTask(refreshed);
    }

    @Transactional
    public void deleteTask(UUID taskId, UUID actorUserId) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        User actor = collaborationNotifier != null
                ? resolveActorUser(task.getWorkspace().getId(), actorUserId)
                : null;
        if (actor != null) {
            collaborationNotifier.onTaskDeleted(task, actor);
        }
        taskRepository.delete(task);
    }

    private PageResponse<TaskResponse> executeSearch(
            UUID workspaceId,
            UUID projectId,
            String search,
            TaskStatus status,
            TaskPriority priority,
            UUID assigneeId,
            Boolean unassignedOnly,
            LocalDate dueFrom,
            LocalDate dueTo,
            List<UUID> labelIds,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        Specification<Task> spec = TaskSpecifications.filterTasks(
                workspaceId,
                projectId,
                search,
                status,
                priority,
                assigneeId,
                unassignedOnly,
                dueFrom,
                dueTo,
                labelIds);
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        Page<Task> resultPage = taskRepository.findAll(spec, pageable);
        return mapTaskPage(resultPage);
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> enrichTaskList(List<Task> tasks) {
        if (tasks.isEmpty()) {
            return List.of();
        }
        List<UUID> taskIds = tasks.stream().map(Task::getId).toList();
        Map<UUID, List<LabelResponse>> labelsByTask = new HashMap<>();
        for (TaskLabel tl : taskLabelRepository.findAllByTaskIdsWithLabel(taskIds)) {
            labelsByTask
                    .computeIfAbsent(tl.getTask().getId(), k -> new java.util.ArrayList<>())
                    .add(LabelService.toResponse(tl.getLabel()));
        }

        Map<UUID, long[]> subtaskCounts = new HashMap<>();
        for (Object[] row : subtaskRepository.countProgressByTaskIds(taskIds)) {
            UUID tid = (UUID) row[0];
            long total = ((Number) row[1]).longValue();
            long completed = ((Number) row[2]).longValue();
            subtaskCounts.put(tid, new long[]{total, completed});
        }

        return tasks.stream()
                .map(t -> {
                    long[] sc = subtaskCounts.getOrDefault(t.getId(), new long[]{0L, 0L});
                    return toResponse(
                            t,
                            labelsByTask.getOrDefault(t.getId(), List.of()),
                            sc[0],
                            sc[1]);
                })
                .toList();
    }

    private PageResponse<TaskResponse> mapTaskPage(Page<Task> resultPage) {
        List<Task> tasks = resultPage.getContent();
        if (tasks.isEmpty()) {
            return PageResponse.from(resultPage.map(t -> toResponse(t, List.of(), 0L, 0L)));
        }

        List<UUID> taskIds = tasks.stream().map(Task::getId).toList();
        Map<UUID, List<LabelResponse>> labelsByTask = new HashMap<>();
        for (TaskLabel tl : taskLabelRepository.findAllByTaskIdsWithLabel(taskIds)) {
            labelsByTask
                    .computeIfAbsent(tl.getTask().getId(), k -> new java.util.ArrayList<>())
                    .add(LabelService.toResponse(tl.getLabel()));
        }

        Map<UUID, long[]> subtaskCounts = new HashMap<>();
        for (Object[] row : subtaskRepository.countProgressByTaskIds(taskIds)) {
            UUID tid = (UUID) row[0];
            long total = ((Number) row[1]).longValue();
            long completed = ((Number) row[2]).longValue();
            subtaskCounts.put(tid, new long[]{total, completed});
        }

        Page<TaskResponse> mapped = resultPage.map(t -> {
            long[] sc = subtaskCounts.getOrDefault(t.getId(), new long[]{0L, 0L});
            return toResponse(
                    t,
                    labelsByTask.getOrDefault(t.getId(), List.of()),
                    sc[0],
                    sc[1]);
        });
        return PageResponse.from(mapped);
    }

    private TaskResponse enrichSingleTask(Task task) {
        List<LabelResponse> labels = taskLabelRepository.findAllByTaskIdWithLabel(task.getId()).stream()
                .map(tl -> LabelService.toResponse(tl.getLabel()))
                .toList();
        long[] sc = subtaskRepository.countProgressByTaskIds(List.of(task.getId())).stream()
                .findFirst()
                .map(row -> new long[]{((Number) row[1]).longValue(), ((Number) row[2]).longValue()})
                .orElse(new long[]{0L, 0L});
        return toResponse(task, labels, sc[0], sc[1]);
    }

    private User resolveActorUser(UUID workspaceId, UUID userId) {
        return workspaceMemberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .map(WorkspaceMember::getUser)
                .orElse(null);
    }

    private Task findTaskWithAccess(
            UUID taskId, UUID userId, WorkspacePermission permission) {
        Task task = taskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        authorizationService.requirePermission(task.getWorkspace().getId(), userId, permission);
        return task;
    }

    private User resolveWorkspaceAssignee(UUID workspaceId, UUID assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        WorkspaceMember member = workspaceMemberRepository
                .findByWorkspaceIdAndUserId(workspaceId, assigneeId)
                .orElseThrow(() -> new BusinessException(
                        "Assignee must be a member of the task's workspace",
                        HttpStatus.BAD_REQUEST,
                        "INVALID_ASSIGNEE"));
        return member.getUser();
    }

    private List<Label> resolveWorkspaceLabels(UUID workspaceId, List<UUID> labelIds) {
        if (labelIds == null || labelIds.isEmpty()) {
            return List.of();
        }
        Set<UUID> uniqueIds = new HashSet<>(labelIds);
        List<Label> found = labelRepository.findAllByIdInAndWorkspaceId(uniqueIds, workspaceId);
        if (found.size() != uniqueIds.size()) {
            throw new BusinessException(
                    "One or more labels do not belong to this workspace",
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LABEL");
        }
        return found;
    }

    private void bindLabels(Task task, Workspace workspace, List<Label> labels) {
        if (labels.isEmpty()) {
            return;
        }
        List<TaskLabel> associations = labels.stream()
                .map(label -> TaskLabel.builder()
                        .id(new TaskLabelId(task.getId(), label.getId()))
                        .task(task)
                        .label(label)
                        .workspace(workspace)
                        .build())
                .toList();
        taskLabelRepository.saveAll(associations);
    }

    private void applyStatusTransition(Task task, TaskStatus newStatus) {
        task.setStatus(newStatus);
        if (newStatus == TaskStatus.DONE) {
            if (task.getCompletedAt() == null) {
                task.setCompletedAt(Instant.now());
            }
        } else {
            task.setCompletedAt(null);
        }
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        int safePage = Math.max(0, page);
        int safeSize = clampPageSize(size);
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir)
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        String sortProperty = switch (sortBy != null ? sortBy : "createdAt") {
            case "updatedAt" -> "updatedAt";
            case "dueDate" -> "dueDate";
            case "priority" -> "priorityRank";
            case "title" -> "title";
            case "position" -> "position";
            default -> "createdAt";
        };
        return PageRequest.of(safePage, safeSize, Sort.by(direction, sortProperty).and(Sort.by("id")));
    }

    private int clampPageSize(int size) {
        if (size <= 0) return DEFAULT_PAGE_SIZE;
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private TaskResponse toResponse(
            Task t, List<LabelResponse> labels, long subtaskCount, long completedSubtaskCount) {
        LocalDate today = LocalDate.now();
        boolean overdue = t.getDueDate() != null
                && t.getDueDate().isBefore(today)
                && t.getStatus() != TaskStatus.DONE;

        return TaskResponse.builder()
                .id(t.getId())
                .workspaceId(t.getWorkspace().getId())
                .projectId(t.getProject().getId())
                .projectName(t.getProject().getName())
                .projectKey(t.getProject().getProjectKey())
                .taskKey(t.getTaskKey())
                .title(t.getTitle())
                .description(t.getDescription())
                .status(t.getStatus())
                .priority(t.getPriority())
                .creatorId(t.getCreator().getId())
                .creatorName(t.getCreator().getFullName())
                .assigneeId(t.getAssignee() != null ? t.getAssignee().getId() : null)
                .assigneeName(t.getAssignee() != null ? t.getAssignee().getFullName() : null)
                .assigneeEmail(t.getAssignee() != null ? t.getAssignee().getEmail() : null)
                .dueDate(t.getDueDate())
                .overdue(overdue)
                .estimatedMinutes(t.getEstimatedMinutes())
                .position(t.getPosition())
                .completedAt(t.getCompletedAt())
                .labels(labels)
                .subtaskCount(subtaskCount)
                .completedSubtaskCount(completedSubtaskCount)
                .version(t.getVersion())
                .createdAt(t.getCreatedAt())
                .updatedAt(t.getUpdatedAt())
                .build();
    }
}
