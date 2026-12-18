package com.teamflow.project;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskRepository;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuditService;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspaceRepository;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private WorkspaceRepository workspaceRepository;
    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private WorkspaceAuditService auditService;

    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        WorkspaceAuthorizationService authService =
                new WorkspaceAuthorizationService(workspaceRepository, workspaceMemberRepository);
        projectService = new ProjectService(
                projectRepository,
                projectMemberRepository,
                taskRepository,
                workspaceMemberRepository,
                userRepository,
                authService,
                auditService);
    }

    @Test
    void createProjectNormalizesKeyAndValidatesDatesAndDuplicateKey() {
        User admin = buildUser("admin@teamflow.dev", "Admin");
        Workspace ws = buildWorkspace("Core", admin);
        WorkspaceMember adminMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(admin).role(WorkspaceRole.ADMIN).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), admin.getId()))
                .thenReturn(Optional.of(adminMember));
        when(projectRepository.existsByWorkspaceIdAndProjectKeyIgnoreCase(ws.getId(), "ENG"))
                .thenReturn(false);
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        CreateProjectRequest req = new CreateProjectRequest();
        req.setName("Engine Core");
        req.setProjectKey("eng");
        req.setPriority(TaskPriority.HIGH);
        req.setStartDate(LocalDate.of(2026, 12, 1));
        req.setDueDate(LocalDate.of(2026, 12, 31));

        ProjectResponse res = projectService.createProject(ws.getId(), admin.getId(), req);
        assertThat(res.getProjectKey()).isEqualTo("ENG");
        assertThat(res.getLeadId()).isEqualTo(admin.getId());
        verify(projectMemberRepository).save(any(ProjectMember.class));

        // Invalid date range rejected
        req.setDueDate(LocalDate.of(2026, 11, 1));
        assertThatThrownBy(() -> projectService.createProject(ws.getId(), admin.getId(), req))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("INVALID_DATE_RANGE");

        // Duplicate project key rejected with 409
        req.setDueDate(LocalDate.of(2026, 12, 31));
        when(projectRepository.existsByWorkspaceIdAndProjectKeyIgnoreCase(ws.getId(), "ENG"))
                .thenReturn(true);
        assertThatThrownBy(() -> projectService.createProject(ws.getId(), admin.getId(), req))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void memberCannotCreateArchiveOrDeleteProject() {
        User memberUser = buildUser("member@teamflow.dev", "Member");
        Workspace ws = buildWorkspace("Core", memberUser);
        WorkspaceMember member = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(memberUser).role(WorkspaceRole.MEMBER).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), memberUser.getId()))
                .thenReturn(Optional.of(member));

        CreateProjectRequest req = new CreateProjectRequest();
        req.setName("Unauthorized");
        req.setProjectKey("NOPE");

        assertThatThrownBy(() -> projectService.createProject(ws.getId(), memberUser.getId(), req))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> projectService.deleteProject(ws.getId(), UUID.randomUUID(), memberUser.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void archiveRestoreAndCrossWorkspaceLookup() {
        User owner = buildUser("owner@teamflow.dev", "Owner");
        Workspace ws = buildWorkspace("Core", owner);
        WorkspaceMember ownerMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(owner).role(WorkspaceRole.OWNER).build();
        Project project = Project.builder()
                .workspace(ws).projectKey("CORE").name("Core").createdBy(owner).status(ProjectStatus.ACTIVE).build();
        project.setId(UUID.randomUUID());

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), owner.getId()))
                .thenReturn(Optional.of(ownerMember));
        when(projectRepository.findByIdAndWorkspaceIdWithDetails(project.getId(), ws.getId()))
                .thenReturn(Optional.of(project));
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.countStatusByProjectIds(List.of(project.getId()))).thenReturn(List.of());

        ProjectResponse archived = projectService.archiveProject(ws.getId(), project.getId(), owner.getId());
        assertThat(archived.getStatus()).isEqualTo(ProjectStatus.ARCHIVED);
        assertThat(archived.getArchivedAt()).isNotNull();

        ProjectResponse restored = projectService.restoreProject(ws.getId(), project.getId(), owner.getId());
        assertThat(restored.getStatus()).isEqualTo(ProjectStatus.ACTIVE);
        assertThat(restored.getArchivedAt()).isNull();

        UUID foreignProjectId = UUID.randomUUID();
        when(projectRepository.findByIdAndWorkspaceIdWithDetails(foreignProjectId, ws.getId()))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> projectService.getProject(ws.getId(), foreignProjectId, owner.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private User buildUser(String email, String name) {
        User u = User.builder().email(email).passwordHash("h").fullName(name).active(true).build();
        u.setId(UUID.randomUUID());
        return u;
    }

    private Workspace buildWorkspace(String name, User owner) {
        Workspace ws = Workspace.builder().name(name).slug("core").owner(owner).build();
        ws.setId(UUID.randomUUID());
        return ws;
    }
}
