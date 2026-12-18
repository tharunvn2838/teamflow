package com.teamflow.workspace;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.auth.CustomAccessDeniedHandler;
import com.teamflow.auth.CustomAuthenticationEntryPoint;
import com.teamflow.auth.JwtAuthenticationFilter;
import com.teamflow.auth.JwtService;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.config.CorsConfig;
import com.teamflow.config.SecurityConfig;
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

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({WorkspaceController.class, InvitationController.class})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class WorkspaceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WorkspaceService workspaceService;
    @MockitoBean
    private WorkspaceInvitationService invitationService;
    @MockitoBean
    private WorkspaceAuditService auditService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserRepository userRepository;

    @Test
    void workspacesRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/workspaces"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    @Test
    void createWorkspaceReturnsCreatedAndValidatesPayload() throws Exception {
        UUID userId = mockAuthenticatedUser("alice@teamflow.dev", "Alice");

        WorkspaceResponse created = WorkspaceResponse.builder()
                .id(UUID.randomUUID())
                .name("Platform Engineering")
                .slug("platform-engineering")
                .currentUserRole(WorkspaceRole.OWNER)
                .defaultMemberRole(WorkspaceRole.MEMBER)
                .memberCount(1L)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(workspaceService.createWorkspace(eq(userId), any(CreateWorkspaceRequest.class)))
                .thenReturn(created);

        mockMvc.perform(post("/api/v1/workspaces")
                        .header("Authorization", "Bearer valid-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Platform Engineering",
                                  "description": "Core SaaS infrastructure"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.slug").value("platform-engineering"))
                .andExpect(jsonPath("$.data.currentUserRole").value("OWNER"));

        mockMvc.perform(post("/api/v1/workspaces")
                        .header("Authorization", "Bearer valid-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "A"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    @Test
    void forbiddenAndNotFoundReturnConsistentJsonErrors() throws Exception {
        UUID userId = mockAuthenticatedUser("outsider@teamflow.dev", "Outsider");
        UUID wsId = UUID.randomUUID();

        when(workspaceService.getWorkspace(wsId, userId))
                .thenThrow(new AccessDeniedException("You do not have access to this workspace"));

        mockMvc.perform(get("/api/v1/workspaces/" + wsId)
                        .header("Authorization", "Bearer valid-jwt"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        UUID missingId = UUID.randomUUID();
        when(workspaceService.getWorkspace(missingId, userId))
                .thenThrow(new ResourceNotFoundException("Workspace not found"));

        mockMvc.perform(get("/api/v1/workspaces/" + missingId)
                        .header("Authorization", "Bearer valid-jwt"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RESOURCE_NOT_FOUND"));
    }

    private UUID mockAuthenticatedUser(String email, String fullName) {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .email(email)
                .passwordHash("hash")
                .fullName(fullName)
                .active(true)
                .build();
        user.setId(userId);

        when(jwtService.parseAndValidate("valid-jwt"))
                .thenReturn(Optional.of(new AuthenticatedUser(userId, email, fullName)));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        return userId;
    }
}
