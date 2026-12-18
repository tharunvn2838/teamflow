package com.teamflow.analytics;

import com.teamflow.activity.ActivityController;
import com.teamflow.activity.ActivityEventService;
import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.auth.CustomAccessDeniedHandler;
import com.teamflow.auth.CustomAuthenticationEntryPoint;
import com.teamflow.auth.JwtService;
import com.teamflow.comment.TaskCommentController;
import com.teamflow.comment.TaskCommentService;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.config.SecurityConfig;
import com.teamflow.notification.NotificationController;
import com.teamflow.notification.NotificationPreferenceService;
import com.teamflow.notification.NotificationService;
import com.teamflow.project.CalendarController;
import com.teamflow.project.MilestoneController;
import com.teamflow.project.MilestoneService;
import com.teamflow.project.ProjectMilestoneRepository;
import com.teamflow.task.TaskService;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        TaskCommentController.class,
        NotificationController.class,
        ActivityController.class,
        MilestoneController.class,
        CalendarController.class,
        AnalyticsController.class
})
@Import({SecurityConfig.class, CustomAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class Phase6ControllersWebMvcTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private JwtService jwtService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private TaskCommentService commentService;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private NotificationPreferenceService preferenceService;
    @MockitoBean private ActivityEventService activityEventService;
    @MockitoBean private MilestoneService milestoneService;
    @MockitoBean private ProjectMilestoneRepository milestoneRepository;
    @MockitoBean private TaskService taskService;
    @MockitoBean private WorkspaceAuthorizationService authorizationService;
    @MockitoBean private AnalyticsService analyticsService;
    @MockitoBean private CsvExportService csvExportService;

    @Test
    void rejectsUnauthenticatedRequestsToPhase6Endpoints() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/tasks/" + id + "/comments")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workspaces/" + id + "/analytics/overview")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workspaces/" + id + "/reports/tasks")).andExpect(status().isUnauthorized());
    }

    @Test
    void servesNotificationsAndCsvReportForAuthenticatedUser() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID wsId = UUID.randomUUID();
        AuthenticatedUser principal = new AuthenticatedUser(userId, "alice@teamflow.dev", "Alice");
        var auth = new UsernamePasswordAuthenticationToken(principal, null, List.of());

        when(notificationService.getUnreadCount(userId)).thenReturn(3L);
        when(csvExportService.exportTaskReportCsv(eq(wsId), eq(userId), any(), any()))
                .thenReturn("Task Key,Title\nCORE-1,\"Hello\"\n");
        when(activityEventService.getWorkspaceActivity(eq(wsId), eq(userId), any(), any(), any()))
                .thenReturn(PageResponse.<com.teamflow.activity.ActivityEventResponse>builder()
                        .items(List.of()).page(0).size(20).totalElements(0).totalPages(0).first(true).last(true).build());

        mockMvc.perform(get("/api/v1/notifications/unread-count").with(authentication(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(3));

        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/activity").with(authentication(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/workspaces/" + wsId + "/reports/tasks").with(authentication(auth)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"teamflow-tasks-report.csv\""))
                .andExpect(content().contentTypeCompatibleWith("text/csv"));
    }
}
