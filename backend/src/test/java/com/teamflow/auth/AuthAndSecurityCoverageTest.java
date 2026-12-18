package com.teamflow.auth;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.config.CorsConfig;
import com.teamflow.config.SecurityConfig;
import com.teamflow.user.User;
import com.teamflow.user.UserController;
import com.teamflow.user.UserMapper;
import com.teamflow.user.UserRepository;
import com.teamflow.user.UserResponse;
import com.teamflow.user.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, UserController.class})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        AuthProperties.class
})
class AuthAndSecurityCoverageTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private AuthService authService;
    @MockitoBean private RefreshTokenService refreshTokenService;
    @MockitoBean private RateLimitService rateLimitService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private UserService userService;

    @Test
    void coversLogoutVerificationResetPasswordSessionsAndRefreshFailureCookieClearing() throws Exception {
        // Logout with X-Forwarded-For clears cookie
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Forwarded-For", "203.0.113.10, 10.0.0.1")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, "old-refresh")))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")))
                .andExpect(jsonPath("$.message").value("Logged out successfully"));
        verify(authService).logout("old-refresh");

        // Refresh error clears refresh cookie before returning error JSON
        when(authService.refresh(any(), any(), any()))
                .thenThrow(new BusinessException("Expired refresh", HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN"));
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, "bad-refresh")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")))
                .andExpect(jsonPath("$.error").value("INVALID_REFRESH_TOKEN"));

        // Verify email, resend verification, forgot password, reset password
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"verify-123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Email verified successfully"));

        mockMvc.perform(post("/api/v1/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@teamflow.dev\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@teamflow.dev\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"reset-123\",\"newPassword\":\"StrongPassword9\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));

        // Authenticated sessions list & revoke
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        User activeUser = User.builder().email("alice@teamflow.dev").fullName("Alice").passwordHash("h").active(true).build();
        activeUser.setId(userId);
        when(jwtService.parseAndValidate("valid-jwt"))
                .thenReturn(Optional.of(new AuthenticatedUser(userId, "alice@teamflow.dev", "Alice")));
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(refreshTokenService.listActiveSessions(eq(userId), eq("cur-rt")))
                .thenReturn(List.of(SessionResponse.builder().id(sessionId).current(true).build()));

        mockMvc.perform(get("/api/v1/auth/sessions")
                        .header("Authorization", "Bearer valid-jwt")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, "cur-rt")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].current").value(true));

        mockMvc.perform(delete("/api/v1/auth/sessions/" + sessionId)
                        .header("Authorization", "Bearer valid-jwt"))
                .andExpect(status().isOk());
        verify(refreshTokenService).revokeSession(userId, sessionId);
    }

    @Test
    void coversJwtFilterEdgeCasesAccessDeniedHandlerAndRealUserMapper() throws Exception {
        UUID userId = UUID.randomUUID();

        // Empty bearer, invalid JWT, inactive user all yield 401
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer   "))
                .andExpect(status().isUnauthorized());

        when(jwtService.parseAndValidate("bad-jwt")).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer bad-jwt"))
                .andExpect(status().isUnauthorized());

        User inactive = User.builder().email("off@teamflow.dev").fullName("Off").passwordHash("h").active(false).build();
        inactive.setId(userId);
        when(jwtService.parseAndValidate("inactive-jwt"))
                .thenReturn(Optional.of(new AuthenticatedUser(userId, "off@teamflow.dev", "Off")));
        when(userRepository.findById(userId)).thenReturn(Optional.of(inactive));
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer inactive-jwt"))
                .andExpect(status().isUnauthorized());

        // AccessDeniedException triggers CustomAccessDeniedHandler with structured 403 payload
        User active = User.builder().email("alice@teamflow.dev").fullName("Alice").passwordHash("h").active(true).build();
        active.setId(userId);
        when(jwtService.parseAndValidate("valid-jwt"))
                .thenReturn(Optional.of(new AuthenticatedUser(userId, "alice@teamflow.dev", "Alice")));
        when(userRepository.findById(userId)).thenReturn(Optional.of(active));
        doThrow(new AccessDeniedException("Forbidden")).when(userService).getCurrentUser(userId);

        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer valid-jwt"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        org.springframework.mock.web.MockHttpServletRequest req =
                new org.springframework.mock.web.MockHttpServletRequest("GET", "/api/v1/workspaces/secret");
        org.springframework.mock.web.MockHttpServletResponse res =
                new org.springframework.mock.web.MockHttpServletResponse();
        new CustomAccessDeniedHandler(new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules())
                .handle(req, res, new AccessDeniedException("Denied"));
        assertThat(res.getStatus()).isEqualTo(403);
        assertThat(res.getContentAsString()).contains("FORBIDDEN");

        // Verify real MapStruct UserMapper implementation
        UserMapper mapper = Mappers.getMapper(UserMapper.class);
        assertThat(mapper.toResponse(null)).isNull();
        active.setEmailVerified(true);
        active.setTimezone("UTC");
        UserResponse mapped = mapper.toResponse(active);
        assertThat(mapped.getEmail()).isEqualTo("alice@teamflow.dev");
        assertThat(mapped.isEmailVerified()).isTrue();
    }
}
