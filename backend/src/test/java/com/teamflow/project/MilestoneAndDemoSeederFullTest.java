package com.teamflow.project;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.teamflow.activity.ActivityEventRepository;
import com.teamflow.activity.ActivityEventService;
import com.teamflow.comment.TaskCommentRepository;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.config.DemoDataSeeder;
import com.teamflow.task.Label;
import com.teamflow.task.LabelRepository;
import com.teamflow.task.SubtaskRepository;
import com.teamflow.task.Task;
import com.teamflow.task.TaskLabelRepository;
import com.teamflow.task.TaskRepository;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import com.teamflow.workspace.WorkspaceRepository;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MilestoneAndDemoSeederFullTest {

    @Mock private ProjectMilestoneRepository milestoneRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private ActivityEventService activityEventService;

    @Mock private UserRepository userRepository;
    @Mock private WorkspaceRepository workspaceRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private LabelRepository labelRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private TaskLabelRepository taskLabelRepository;
    @Mock private SubtaskRepository subtaskRepository;
    @Mock private TaskCommentRepository commentRepository;
    @Mock private ActivityEventRepository activityEventRepository;

    @Test
    void milestoneLifecycleCreateUpdateCompleteReopenAndDeleteEnforcesRbac() {
        MilestoneService service = new MilestoneService(
                milestoneRepository, projectRepository, authorizationService, activityEventService);

        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        Project proj = Project.builder().workspace(ws).projectKey("CORE").name("Core Platform").build();
        ReflectionTestUtils.setField(proj, "id", projId);
        User actor = User.builder().email("admin@teamflow.local").fullName("Priya").passwordHash("h").build();
        ReflectionTestUtils.setField(actor, "id", actorId);
        WorkspaceMember admin = WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.ADMIN).build();

        when(projectRepository.findByIdWithWorkspace(projId)).thenReturn(Optional.of(proj));
        when(authorizationService.requirePermission(wsId, actorId, WorkspacePermission.PROJECT_MANAGE)).thenReturn(admin);
        when(milestoneRepository.save(any())).thenAnswer(inv -> {
            ProjectMilestone m = inv.getArgument(0);
            if (m.getId() == null) ReflectionTestUtils.setField(m, "id", UUID.randomUUID());
            return m;
        });

        CreateMilestoneRequest createReq = new CreateMilestoneRequest();
        createReq.setTitle("GA Release");
        createReq.setDescription("All checks green");
        createReq.setTargetDate(LocalDate.now().plusDays(7));
        MilestoneResponse created = service.createMilestone(projId, actorId, createReq);
        assertThat(created.getTitle()).isEqualTo("GA Release");
        assertThat(created.isCompleted()).isFalse();

        // Update & Complete -> Reopen -> Blank title validation
        ProjectMilestone stored = ProjectMilestone.builder()
                .workspace(ws).project(proj).title("GA Release").targetDate(createReq.getTargetDate())
                .completed(false).createdBy(actor).build();
        UUID milestoneId = created.getId();
        ReflectionTestUtils.setField(stored, "id", milestoneId);
        when(milestoneRepository.findByIdWithDetails(milestoneId)).thenReturn(Optional.of(stored));

        UpdateMilestoneRequest completeReq = new UpdateMilestoneRequest();
        completeReq.setTitle("GA v1.0");
        completeReq.setDescription("Updated notes");
        completeReq.setTargetDate(LocalDate.now().plusDays(10));
        completeReq.setCompleted(true);
        MilestoneResponse completed = service.updateMilestone(milestoneId, actorId, completeReq);
        assertThat(completed.isCompleted()).isTrue();
        assertThat(completed.getCompletedAt()).isNotNull();

        UpdateMilestoneRequest reopenReq = new UpdateMilestoneRequest();
        reopenReq.setCompleted(false);
        MilestoneResponse reopened = service.updateMilestone(milestoneId, actorId, reopenReq);
        assertThat(reopened.isCompleted()).isFalse();
        assertThat(reopened.getCompletedAt()).isNull();

        UpdateMilestoneRequest blankReq = new UpdateMilestoneRequest();
        blankReq.setTitle("   ");
        assertThatThrownBy(() -> service.updateMilestone(milestoneId, actorId, blankReq))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        when(milestoneRepository.findAllByProjectIdOrderByTargetDateAscCreatedAtAsc(projId))
                .thenReturn(List.of(stored));
        assertThat(service.listProjectMilestones(projId, actorId)).hasSize(1);

        service.deleteMilestone(milestoneId, actorId);
        verify(milestoneRepository).delete(stored);
    }

    @Test
    void demoSeederPopulatesWorkspaceProjectsTasksAndActivityOnFreshDatabase() {
        ActivityEventService actSvc = new ActivityEventService(
                activityEventRepository, authorizationService, projectRepository, taskRepository, new ObjectMapper());
        DemoDataSeeder seeder = new DemoDataSeeder(
                userRepository, workspaceRepository, workspaceMemberRepository,
                projectRepository, projectMemberRepository, milestoneRepository,
                labelRepository, taskRepository, taskLabelRepository,
                subtaskRepository, commentRepository, actSvc, new BCryptPasswordEncoder(4));
        ReflectionTestUtils.setField(seeder, "demoSeedPassword", "DemoFlow!2026");

        when(workspaceRepository.existsBySlug("acme-product-engineering")).thenReturn(false);
        when(userRepository.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
        when(userRepository.save(any())).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) ReflectionTestUtils.setField(u, "id", UUID.randomUUID());
            return u;
        });
        when(workspaceRepository.save(any())).thenAnswer(inv -> {
            Workspace w = inv.getArgument(0);
            ReflectionTestUtils.setField(w, "id", UUID.randomUUID());
            return w;
        });
        when(projectRepository.save(any())).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            ReflectionTestUtils.setField(p, "id", UUID.randomUUID());
            return p;
        });
        when(labelRepository.save(any())).thenAnswer(inv -> {
            Label l = inv.getArgument(0);
            ReflectionTestUtils.setField(l, "id", UUID.randomUUID());
            return l;
        });
        when(taskRepository.save(any())).thenAnswer(inv -> {
            Task t = inv.getArgument(0);
            ReflectionTestUtils.setField(t, "id", UUID.randomUUID());
            return t;
        });

        seeder.run(new DefaultApplicationArguments());
        verify(workspaceRepository).save(any(Workspace.class));
        verify(projectRepository, atLeastOnce()).save(any(Project.class));
        verify(taskRepository, atLeastOnce()).save(any(Task.class));
        verify(activityEventRepository, atLeastOnce()).save(any());
    }
}
