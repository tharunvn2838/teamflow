package com.teamflow.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.teamflow.activity.ActivityController;
import com.teamflow.activity.ActivityEventService;
import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.auth.CustomAccessDeniedHandler;
import com.teamflow.auth.CustomAuthenticationEntryPoint;
import com.teamflow.auth.JwtAuthenticationFilter;
import com.teamflow.auth.JwtService;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.notification.NotificationController;
import com.teamflow.notification.NotificationPreferenceResponse;
import com.teamflow.notification.NotificationPreferenceService;
import com.teamflow.notification.NotificationService;
import com.teamflow.project.CalendarController;
import com.teamflow.project.CalendarResponse;
import com.teamflow.project.MilestoneController;
import com.teamflow.project.MilestoneResponse;
import com.teamflow.project.MilestoneService;
import com.teamflow.project.ProjectMilestoneRepository;
import com.teamflow.task.LabelController;
import com.teamflow.task.LabelResponse;
import com.teamflow.task.LabelService;
import com.teamflow.task.TaskService;
import com.teamflow.task.TaskWatcherController;
import com.teamflow.task.TaskWatcherService;
import com.teamflow.user.UserController;
import com.teamflow.user.UserRepository;
import com.teamflow.user.UserResponse;
import com.teamflow.user.UserService;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspacePermission;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        UserController.class,
        NotificationController.class,
        ActivityController.class,
        MilestoneController.class,
        CalendarController.class,
        LabelController.class,
        TaskWatcherController.class
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, CustomAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class BackendWebMvcControllersFullTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private JwtService jwtService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private UserService userService;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private NotificationPreferenceService preferenceService;
    @MockitoBean private ActivityEventService activityEventService;
    @MockitoBean private MilestoneService milestoneService;
    @MockitoBean private TaskService taskService;
    @MockitoBean private ProjectMilestoneRepository milestoneRepository;
    @MockitoBean private WorkspaceAuthorizationService authorizationService;
    @MockitoBean private LabelService labelService;
    @MockitoBean private TaskWatcherService watcherService;

    private UsernamePasswordAuthenticationToken auth(UUID userId) {
        return new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(userId, "alex@teamflow.local", "Alex"), null, List.of());
    }

    @Test
    void enforcesAuthenticationAndServesUserNotificationActivityCalendarMilestoneLabelAndWatcherApis() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();

        // Unauthenticated rejects with 401
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());

        when(userService.getCurrentUser(userId))
                .thenReturn(UserResponse.builder().id(userId).email("alex@teamflow.local").fullName("Alex").build());
        mockMvc.perform(get("/api/v1/users/me").with(authentication(auth(userId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("alex@teamflow.local"));

        when(notificationService.getUnreadCount(userId)).thenReturn(3L);
        mockMvc.perform(get("/api/v1/notifications/unread-count").with(authentication(auth(userId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(3));

        when(preferenceService.getPreferences(userId))
                .thenReturn(NotificationPreferenceResponse.builder().userId(userId).inAppEnabled(true).reminderHoursBefore(24).build());
        mockMvc.perform(get("/api/v1/users/me/notification-preferences").with(authentication(auth(userId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inAppEnabled").value(true));

        when(activityEventService.getWorkspaceActivity(eq(wsId), eq(userId), any(), any(), any()))
                .thenReturn(PageResponse.<com.teamflow.activity.ActivityEventResponse>builder()
                        .items(List.of()).page(0).size(20).totalElements(0).totalPages(0).first(true).last(true).build());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/activity").with(authentication(auth(userId))))
                .andExpect(status().isOk());

        when(taskService.listWorkspaceTasks(
                        eq(wsId), eq(userId), any(), any(), any(), any(), any(), eq(false),
                        any(LocalDate.class), any(LocalDate.class), any(), eq(0), eq(100), eq("dueDate"), eq("asc")))
                .thenReturn(PageResponse.<com.teamflow.task.TaskResponse>builder()
                        .items(List.of()).page(0).size(100).totalElements(0).totalPages(0).first(true).last(true).build());
        when(milestoneRepository.findForCalendar(eq(wsId), any(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/calendar").with(authentication(auth(userId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasks").isArray());

        when(milestoneService.createMilestone(eq(projId), eq(userId), any()))
                .thenReturn(MilestoneResponse.builder().id(UUID.randomUUID()).title("GA").targetDate(LocalDate.now().plusDays(3)).build());
        mockMvc.perform(post("/api/v1/projects/" + projId + "/milestones")
                        .with(authentication(auth(userId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"GA\",\"targetDate\":\"" + LocalDate.now().plusDays(3) + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("GA"));

        when(labelService.createLabel(eq(wsId), eq(userId), any()))
                .thenReturn(LabelResponse.builder().id(UUID.randomUUID()).name("Backend").color("#4f46e5").build());
        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/labels")
                        .with(authentication(auth(userId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Backend\",\"color\":\"#4f46e5\"}"))
                .andExpect(status().isCreated());

        when(watcherService.followTask(taskId, userId)).thenReturn(List.of());
        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/watch").with(authentication(auth(userId))))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/tasks/" + taskId + "/watch").with(authentication(auth(userId))))
                .andExpect(status().isOk());

        // Validation rejects empty milestone title with 400
        mockMvc.perform(patch("/api/v1/users/me")
                        .with(authentication(auth(userId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
