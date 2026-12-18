package com.teamflow.project;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.auth.CustomAccessDeniedHandler;
import com.teamflow.auth.CustomAuthenticationEntryPoint;
import com.teamflow.auth.JwtAuthenticationFilter;
import com.teamflow.auth.JwtService;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.config.CorsConfig;
import com.teamflow.config.SecurityConfig;
import com.teamflow.task.CreateTaskRequest;
import com.teamflow.task.LabelController;
import com.teamflow.task.LabelService;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ProjectController.class, TaskController.class, LabelController.class})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class ProjectAndTaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;
    @MockitoBean
    private TaskService taskService;
    @MockitoBean
    private SubtaskService subtaskService;
    @MockitoBean
    private LabelService labelService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserRepository userRepository;

    @Test
    void endpointsRequireAuthenticationAndEnforceValidation() throws Exception {
        UUID wsId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/projects"))
                .andExpect(status().isUnauthorized());

        UUID userId = mockUser("lead@teamflow.dev", "Lead");

        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/projects")
                        .header("Authorization", "Bearer valid-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"projectKey\":\"1bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        ProjectResponse project = ProjectResponse.builder()
                .id(UUID.randomUUID())
                .workspaceId(wsId)
                .projectKey("ENG")
                .name("Engineering")
                .status(ProjectStatus.ACTIVE)
                .priority(TaskPriority.HIGH)
                .build();

        when(projectService.createProject(eq(wsId), eq(userId), any(CreateProjectRequest.class)))
                .thenReturn(project);

        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/projects")
                        .header("Authorization", "Bearer valid-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Engineering\",\"projectKey\":\"ENG\",\"priority\":\"HIGH\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.projectKey").value("ENG"));
    }

    @Test
    void taskCreationSearchAndForbiddenResponsesWorkCorrectly() throws Exception {
        UUID userId = mockUser("dev@teamflow.dev", "Dev");
        UUID projectId = UUID.randomUUID();

        TaskResponse task = TaskResponse.builder()
                .id(UUID.randomUUID())
                .projectId(projectId)
                .taskKey("ENG-1")
                .title("Ship Phase 4")
                .status(TaskStatus.TODO)
                .priority(TaskPriority.URGENT)
                .build();

        when(taskService.createTask(eq(projectId), eq(userId), any(CreateTaskRequest.class)))
                .thenReturn(task);

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/tasks")
                        .header("Authorization", "Bearer valid-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Ship Phase 4\",\"priority\":\"URGENT\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.taskKey").value("ENG-1"));

        when(taskService.listProjectTasks(
                eq(projectId), eq(userId), any(), any(), any(), any(), any(), any(), any(), any(),
                anyInt(), anyInt(), any(), any()))
                .thenReturn(PageResponse.<TaskResponse>builder()
                        .items(List.of(task))
                        .page(0)
                        .size(20)
                        .totalElements(1)
                        .totalPages(1)
                        .first(true)
                        .last(true)
                        .build());

        mockMvc.perform(get("/api/v1/projects/" + projectId + "/tasks?search=Phase&status=TODO")
                        .header("Authorization", "Bearer valid-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].taskKey").value("ENG-1"))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        UUID foreignTaskId = UUID.randomUUID();
        when(taskService.getTask(foreignTaskId, userId))
                .thenThrow(new AccessDeniedException("You do not have access to this workspace"));

        mockMvc.perform(get("/api/v1/tasks/" + foreignTaskId)
                        .header("Authorization", "Bearer valid-jwt"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
    }

    private UUID mockUser(String email, String name) {
        UUID userId = UUID.randomUUID();
        User u = User.builder().email(email).passwordHash("h").fullName(name).active(true).build();
        u.setId(userId);
        when(jwtService.parseAndValidate("valid-jwt"))
                .thenReturn(Optional.of(new AuthenticatedUser(userId, email, name)));
        when(userRepository.findById(userId)).thenReturn(Optional.of(u));
        return userId;
    }
}
