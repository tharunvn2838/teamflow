package com.teamflow.workspace;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.auth.CustomAccessDeniedHandler;
import com.teamflow.auth.CustomAuthenticationEntryPoint;
import com.teamflow.auth.JwtAuthenticationFilter;
import com.teamflow.auth.JwtService;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.config.CorsConfig;
import com.teamflow.config.SecurityConfig;
import com.teamflow.project.ProjectController;
import com.teamflow.project.ProjectMemberResponse;
import com.teamflow.project.ProjectResponse;
import com.teamflow.project.ProjectService;
import com.teamflow.project.ProjectStatus;
import com.teamflow.task.LabelController;
import com.teamflow.task.LabelResponse;
import com.teamflow.task.LabelService;
import com.teamflow.task.SubtaskResponse;
import com.teamflow.task.SubtaskService;
import com.teamflow.task.TaskController;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskResponse;
import com.teamflow.task.TaskService;
import com.teamflow.task.TaskStatus;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({
        WorkspaceController.class,
        InvitationController.class,
        ProjectController.class,
        TaskController.class,
        LabelController.class
})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class WorkspaceAndProjectWebMvcFullTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private WorkspaceService workspaceService;
    @MockitoBean private WorkspaceInvitationService invitationService;
    @MockitoBean private WorkspaceAuditService auditService;
    @MockitoBean private ProjectService projectService;
    @MockitoBean private TaskService taskService;
    @MockitoBean private SubtaskService subtaskService;
    @MockitoBean private LabelService labelService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private UserRepository userRepository;

    @Test
    void exercisesWorkspaceInvitationProjectTaskAndSubtaskEndpoints() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID wsId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID invId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID subtaskId = UUID.randomUUID();
        UUID labelId = UUID.randomUUID();

        User user = User.builder().email("alice@teamflow.dev").fullName("Alice").passwordHash("h").active(true).build();
        user.setId(userId);
        when(jwtService.parseAndValidate("tok"))
                .thenReturn(Optional.of(new AuthenticatedUser(userId, "alice@teamflow.dev", "Alice")));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        WorkspaceResponse wsRes = WorkspaceResponse.builder().id(wsId).name("Acme").slug("acme").currentUserRole(WorkspaceRole.OWNER).build();
        when(workspaceService.listUserWorkspaces(userId)).thenReturn(List.of(wsRes));
        when(workspaceService.getWorkspace(wsId, userId)).thenReturn(wsRes);
        when(workspaceService.updateWorkspace(eq(wsId), eq(userId), any())).thenReturn(wsRes);
        when(workspaceService.listMembers(wsId, userId)).thenReturn(List.of(WorkspaceMemberResponse.builder().userId(memberId).role(WorkspaceRole.ADMIN).build()));
        when(workspaceService.updateMemberRole(eq(wsId), eq(userId), eq(memberId), any()))
                .thenReturn(WorkspaceMemberResponse.builder().userId(memberId).role(WorkspaceRole.MEMBER).build());
        when(workspaceService.transferOwnership(eq(wsId), eq(userId), any())).thenReturn(wsRes);
        when(auditService.listRecentLogs(wsId, userId)).thenReturn(List.of());

        WorkspaceInvitationResponse invRes = WorkspaceInvitationResponse.builder().id(invId).email("bob@teamflow.dev").role(WorkspaceRole.MEMBER).build();
        when(invitationService.inviteMember(eq(wsId), eq(userId), any())).thenReturn(invRes);
        when(invitationService.listWorkspaceInvitations(wsId, userId)).thenReturn(List.of(invRes));
        when(invitationService.resendInvitation(wsId, userId, invId)).thenReturn(invRes);
        when(invitationService.listMyPendingInvitations(userId)).thenReturn(List.of(invRes));
        when(invitationService.previewInvitation("inv-tok", userId)).thenReturn(InvitationPreviewResponse.builder().workspaceName("Acme").build());
        when(invitationService.acceptInvitationByToken("inv-tok", userId)).thenReturn(wsRes);
        when(invitationService.acceptInvitationById(invId, userId)).thenReturn(wsRes);

        mockMvc.perform(get("/api/v1/workspaces").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/workspaces/" + wsId).header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Acme 2\",\"defaultMemberRole\":\"MEMBER\",\"allowMemberInvites\":true}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/leave").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/members").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/workspaces/" + wsId + "/members/" + memberId + "/role").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MEMBER\"}")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/workspaces/" + wsId + "/members/" + memberId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/transfer-ownership").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"targetMemberId\":\"" + memberId + "\"}")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/audit-logs").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/invitations").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"bob@teamflow.dev\",\"role\":\"MEMBER\"}")).andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/invitations").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/invitations/" + invId + "/resend").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/workspaces/" + wsId + "/invitations/" + invId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/workspaces/" + wsId).header("Authorization", "Bearer tok")).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/invitations/me").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/invitations/inv-tok").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/invitations/inv-tok/accept").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/invitations/inv-tok/decline").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/invitations/id/" + invId + "/accept").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/invitations/id/" + invId + "/decline").header("Authorization", "Bearer tok")).andExpect(status().isOk());

        ProjectResponse projRes = ProjectResponse.builder().id(projId).workspaceId(wsId).name("Core").projectKey("CORE").status(ProjectStatus.ACTIVE).build();
        when(projectService.listProjects(eq(wsId), eq(userId), anyBoolean())).thenReturn(List.of(projRes));
        when(projectService.getProject(wsId, projId, userId)).thenReturn(projRes);
        when(projectService.updateProject(eq(wsId), eq(projId), eq(userId), any())).thenReturn(projRes);
        when(projectService.archiveProject(wsId, projId, userId)).thenReturn(projRes);
        when(projectService.restoreProject(wsId, projId, userId)).thenReturn(projRes);
        when(projectService.listProjectMembers(wsId, projId, userId)).thenReturn(List.of(ProjectMemberResponse.builder().userId(userId).build()));
        when(projectService.addProjectMember(eq(wsId), eq(projId), eq(userId), any())).thenReturn(ProjectMemberResponse.builder().userId(memberId).build());

        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/projects").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/projects/" + projId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/workspaces/" + wsId + "/projects/" + projId).header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Core V2\",\"status\":\"ACTIVE\",\"priority\":\"HIGH\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/projects/" + projId + "/archive").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/projects/" + projId + "/restore").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/projects/" + projId + "/members").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/projects/" + projId + "/members").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"" + memberId + "\"}")).andExpect(status().isCreated());
        mockMvc.perform(delete("/api/v1/workspaces/" + wsId + "/projects/" + projId + "/members/" + memberId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/workspaces/" + wsId + "/projects/" + projId).header("Authorization", "Bearer tok")).andExpect(status().isOk());

        TaskResponse taskRes = TaskResponse.builder().id(taskId).taskKey("CORE-1").title("T").status(TaskStatus.TODO).priority(TaskPriority.MEDIUM).build();
        when(taskService.listWorkspaceTasks(eq(wsId), eq(userId), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any()))
                .thenReturn(PageResponse.<TaskResponse>builder().items(List.of(taskRes)).build());
        when(taskService.listAssignedToMe(eq(userId), any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any(), any()))
                .thenReturn(PageResponse.<TaskResponse>builder().items(List.of(taskRes)).build());
        when(taskService.getTask(taskId, userId)).thenReturn(taskRes);
        when(taskService.updateTask(eq(taskId), eq(userId), any())).thenReturn(taskRes);
        when(taskService.updateTaskStatus(eq(taskId), eq(userId), any())).thenReturn(taskRes);
        when(taskService.moveTask(eq(taskId), eq(userId), any())).thenReturn(taskRes);
        when(taskService.updateTaskAssignee(eq(taskId), eq(userId), any())).thenReturn(taskRes);
        when(taskService.updateTaskDueDate(eq(taskId), eq(userId), any())).thenReturn(taskRes);
        when(taskService.attachLabel(taskId, labelId, userId)).thenReturn(taskRes);
        when(taskService.detachLabel(taskId, labelId, userId)).thenReturn(taskRes);
        when(subtaskService.listSubtasks(taskId, userId)).thenReturn(List.of(SubtaskResponse.builder().id(subtaskId).title("Sub").build()));
        when(subtaskService.createSubtask(eq(taskId), eq(userId), any())).thenReturn(SubtaskResponse.builder().id(subtaskId).title("Sub").build());
        when(subtaskService.updateSubtask(eq(taskId), eq(subtaskId), eq(userId), any())).thenReturn(SubtaskResponse.builder().id(subtaskId).completed(true).build());
        when(subtaskService.reorderSubtasks(eq(taskId), eq(userId), any())).thenReturn(List.of());
        when(labelService.listLabels(wsId, userId)).thenReturn(List.of(LabelResponse.builder().id(labelId).name("Bug").build()));

        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/tasks").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tasks/assigned-to-me").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tasks/" + taskId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/tasks/" + taskId).header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Updated\",\"status\":\"TODO\",\"priority\":\"MEDIUM\"}")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/status").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/move").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"targetStatus\":\"IN_REVIEW\",\"targetIndex\":0}")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/assignee").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"assigneeId\":\"" + userId + "\"}")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/due-date").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"dueDate\":\"2026-12-30\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/labels/" + labelId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/tasks/" + taskId + "/labels/" + labelId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tasks/" + taskId + "/subtasks").header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/subtasks").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Sub\"}")).andExpect(status().isCreated());
        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/subtasks/" + subtaskId).header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"completed\":true}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/tasks/" + taskId + "/subtasks/reorder").header("Authorization", "Bearer tok")
                .contentType(MediaType.APPLICATION_JSON).content("{\"orderedSubtaskIds\":[\"" + subtaskId + "\"]}")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/tasks/" + taskId + "/subtasks/" + subtaskId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/tasks/" + taskId).header("Authorization", "Bearer tok")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/labels").header("Authorization", "Bearer tok")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("Bug"));
    }
}
