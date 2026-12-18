package com.teamflow.task;

import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.BusinessException;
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
import com.teamflow.workspace.WorkspaceRole;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceCoverageTest {

    @Mock private TaskRepository taskRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private LabelRepository labelRepository;
    @Mock private TaskLabelRepository taskLabelRepository;
    @Mock private SubtaskRepository subtaskRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private CollaborationNotifier collaborationNotifier;

    private TaskService taskService;

    @BeforeEach
    void setUp() {
        taskService = new TaskService(
                taskRepository, projectRepository, labelRepository, taskLabelRepository,
                subtaskRepository, workspaceMemberRepository, authorizationService);
        ReflectionTestUtils.setField(taskService, "collaborationNotifier", collaborationNotifier);
    }

    @Test
    @SuppressWarnings("unchecked")
    void coversCreateTaskValidationsListPaginationSortingEnrichAssignAndStatus() {
        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID assigneeId = UUID.randomUUID();
        UUID labelId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        Project project = Project.builder()
                .workspace(ws).projectKey("ENG").name("Core").status(ProjectStatus.ACTIVE).nextTaskNumber(4).build();
        ReflectionTestUtils.setField(project, "id", projId);
        User actor = User.builder().email("a@teamflow.dev").fullName("Alice").passwordHash("h").build();
        ReflectionTestUtils.setField(actor, "id", actorId);
        User assignee = User.builder().email("b@teamflow.dev").fullName("Bob").passwordHash("h").build();
        ReflectionTestUtils.setField(assignee, "id", assigneeId);
        WorkspaceMember actorMember = WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.MEMBER).build();
        WorkspaceMember assigneeMember = WorkspaceMember.builder().workspace(ws).user(assignee).role(WorkspaceRole.MEMBER).build();
        Label label = Label.builder().workspace(ws).name("Backend").color("#2563EB").build();
        ReflectionTestUtils.setField(label, "id", labelId);

        when(projectRepository.findByIdForUpdate(projId)).thenReturn(Optional.of(project));
        when(projectRepository.findByIdWithWorkspace(projId)).thenReturn(Optional.of(project));
        when(authorizationService.requirePermission(wsId, actorId, WorkspacePermission.TASK_WRITE)).thenReturn(actorMember);
        when(authorizationService.requirePermission(wsId, actorId, WorkspacePermission.WORKSPACE_READ)).thenReturn(actorMember);

        // Rejects non-workspace assignee
        CreateTaskRequest badAssigneeReq = new CreateTaskRequest();
        badAssigneeReq.setTitle("Bad Assignee");
        badAssigneeReq.setAssigneeId(UUID.randomUUID());
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, badAssigneeReq.getAssigneeId()))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> taskService.createTask(projId, actorId, badAssigneeReq))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("INVALID_ASSIGNEE");

        // Rejects invalid/foreign labels
        CreateTaskRequest badLabelReq = new CreateTaskRequest();
        badLabelReq.setTitle("Bad Label");
        badLabelReq.setLabelIds(List.of(labelId));
        when(labelRepository.findAllByIdInAndWorkspaceId(any(), any())).thenReturn(List.of());
        assertThatThrownBy(() -> taskService.createTask(projId, actorId, badLabelReq))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("INVALID_LABEL");

        // Successful DONE task creation increments task number, sets completedAt, binds label
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, assigneeId)).thenReturn(Optional.of(assigneeMember));
        when(labelRepository.findAllByIdInAndWorkspaceId(any(), any())).thenReturn(List.of(label));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
            Task t = inv.getArgument(0);
            if (t.getId() == null) ReflectionTestUtils.setField(t, "id", UUID.randomUUID());
            return t;
        });

        CreateTaskRequest doneReq = new CreateTaskRequest();
        doneReq.setTitle("  Ship release notes  ");
        doneReq.setDescription("  Details  ");
        doneReq.setStatus(TaskStatus.DONE);
        doneReq.setPriority(TaskPriority.URGENT);
        doneReq.setAssigneeId(assigneeId);
        doneReq.setLabelIds(List.of(labelId));

        TaskResponse created = taskService.createTask(projId, actorId, doneReq);
        assertThat(created.getTaskKey()).isEqualTo("ENG-4");
        assertThat(created.getCompletedAt()).isNotNull();
        assertThat(created.getLabels()).hasSize(1);

        // Archived project rejected
        project.setStatus(ProjectStatus.ARCHIVED);
        assertThatThrownBy(() -> taskService.createTask(projId, actorId, doneReq))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);
        project.setStatus(ProjectStatus.ACTIVE);

        // List project tasks with populated result page + subtask/label enrichment + sort variants
        Task t1 = Task.builder()
                .workspace(ws).project(project).taskKey("ENG-4").title("Ship")
                .status(TaskStatus.TODO).priority(TaskPriority.HIGH).creator(actor).assignee(assignee)
                .dueDate(LocalDate.now().minusDays(2)).build();
        UUID t1Id = UUID.randomUUID();
        ReflectionTestUtils.setField(t1, "id", t1Id);
        TaskLabel tl = TaskLabel.builder().id(new TaskLabelId(t1Id, labelId)).task(t1).label(label).workspace(ws).build();

        when(taskRepository.findAll(any(Specification.class), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(t1), PageRequest.of(0, 20), 1));
        when(taskLabelRepository.findAllByTaskIdsWithLabel(List.of(t1Id))).thenReturn(List.of(tl));
        when(subtaskRepository.countProgressByTaskIds(List.of(t1Id)))
                .thenReturn(Collections.singletonList(new Object[]{t1Id, 3L, 1L}));

        for (String sortBy : List.of("updatedAt", "dueDate", "priority", "title", "position", "createdAt")) {
            PageResponse<TaskResponse> page = taskService.listProjectTasks(
                    projId, actorId, "ship", TaskStatus.TODO, TaskPriority.HIGH, assigneeId, false,
                    LocalDate.now().minusDays(5), LocalDate.now(), List.of(labelId), 0, 200, sortBy, "asc");
            assertThat(page.getItems()).hasSize(1);
            assertThat(page.getItems().get(0).isOverdue()).isTrue();
            assertThat(page.getItems().get(0).getSubtaskCount()).isEqualTo(3L);
        }

        // Enrich list empty vs non-empty + assign & status update
        assertThat(taskService.enrichTaskList(List.of())).isEmpty();
        assertThat(taskService.enrichTaskList(List.of(t1))).hasSize(1);

        when(taskRepository.findByIdWithDetails(t1Id)).thenReturn(Optional.of(t1));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, actorId)).thenReturn(Optional.of(actorMember));
        when(taskLabelRepository.findAllByTaskIdWithLabel(t1Id)).thenReturn(List.of(tl));

        UpdateTaskAssigneeRequest assignReq = new UpdateTaskAssigneeRequest();
        assignReq.setAssigneeId(actorId);
        TaskResponse reassigned = taskService.updateTaskAssignee(t1Id, actorId, assignReq);
        assertThat(reassigned.getAssigneeId()).isEqualTo(actorId);

        UpdateTaskStatusRequest statusReq = new UpdateTaskStatusRequest();
        statusReq.setStatus(TaskStatus.IN_REVIEW);
        TaskResponse statusUpdated = taskService.updateTaskStatus(t1Id, actorId, statusReq);
        assertThat(statusUpdated.getStatus()).isEqualTo(TaskStatus.IN_REVIEW);
        assertThat(statusUpdated.getCompletedAt()).isNull();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void buildsJpaSpecificationPredicatesForAllFilters() {
        Specification<Task> spec = TaskSpecifications.filterTasks(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "auth",
                TaskStatus.IN_PROGRESS,
                TaskPriority.HIGH,
                UUID.randomUUID(),
                false,
                LocalDate.now().minusDays(7),
                LocalDate.now(),
                List.of(UUID.randomUUID()));

        var lenient = org.mockito.Mockito.withSettings().strictness(org.mockito.quality.Strictness.LENIENT);
        Root<Task> root = mock(Root.class, lenient);
        Root<Object> subRoot = mock(Root.class, lenient);
        CriteriaQuery<?> query = mock(CriteriaQuery.class, lenient);
        jakarta.persistence.criteria.Subquery subquery = mock(jakarta.persistence.criteria.Subquery.class, lenient);
        CriteriaBuilder cb = mock(CriteriaBuilder.class, lenient);
        Path path = mock(Path.class, lenient);
        Join join = mock(Join.class, lenient);
        Predicate pred = mock(Predicate.class, lenient);

        when(root.get(anyString())).thenReturn(path);
        when(path.get(anyString())).thenReturn(path);
        when(root.join(anyString(), any())).thenReturn(join);
        when(join.get(anyString())).thenReturn(path);
        when(query.subquery(any())).thenReturn(subquery);
        when(subquery.from(any(Class.class))).thenReturn(subRoot);
        when(subRoot.get(anyString())).thenReturn(path);
        when(subRoot.join(anyString(), any())).thenReturn(join);
        when(subquery.select(any())).thenReturn(subquery);
        when(subquery.where(any(Predicate.class))).thenReturn(subquery);
        when(subquery.where(any(Predicate[].class))).thenReturn(subquery);
        when(cb.exists(any())).thenReturn(pred);
        when(cb.equal(any(), any())).thenReturn(pred);
        when(cb.lower(any())).thenReturn(path);
        when(cb.like(any(), anyString())).thenReturn(pred);
        when(cb.or(any(Predicate.class), any(Predicate.class), any(Predicate.class))).thenReturn(pred);
        when(cb.greaterThanOrEqualTo(any(), any(LocalDate.class))).thenReturn(pred);
        when(cb.lessThanOrEqualTo(any(), any(LocalDate.class))).thenReturn(pred);
        when(path.in(any(java.util.Collection.class))).thenReturn(pred);
        when(cb.and(any(Predicate[].class))).thenReturn(pred);

        assertThat(spec.toPredicate(root, query, cb)).isSameAs(pred);
        verify(query).subquery(UUID.class);
        verify(cb).exists(subquery);

        // Also exercise unassignedOnly=true branch
        Specification<Task> unassignedSpec = TaskSpecifications.filterTasks(
                UUID.randomUUID(), null, null, null, null, null, true, null, null, null);
        when(cb.isNull(any())).thenReturn(pred);
        assertThat(unassignedSpec.toPredicate(root, query, cb)).isSameAs(pred);
    }
}
