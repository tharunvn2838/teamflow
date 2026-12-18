package com.teamflow.auth;

import com.teamflow.config.CorsConfig;
import com.teamflow.config.SecurityConfig;
import com.teamflow.user.User;
import com.teamflow.user.UserController;
import com.teamflow.user.UserRepository;
import com.teamflow.user.UserResponse;
import com.teamflow.user.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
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
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private RefreshTokenService refreshTokenService;
    @MockitoBean
    private RateLimitService rateLimitService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private UserService userService;

    @Test
    void registerReturnsCreatedForValidInputAndBadRequestForWeakPassword() throws Exception {
        UserResponse created = UserResponse.builder()
                .id(UUID.randomUUID())
                .email("alice@teamflow.dev")
                .fullName("Alice Mercer")
                .emailVerified(false)
                .active(true)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(authService.register(any(RegisterRequest.class))).thenReturn(created);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice Mercer",
                                  "email": "alice@teamflow.dev",
                                  "password": "StrongPassword1"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("alice@teamflow.dev"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "A",
                                  "email": "not-an-email",
                                  "password": "weak"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void loginSetsHttpOnlyRefreshCookieAndReturnsAccessToken() throws Exception {
        UUID userId = UUID.randomUUID();
        AuthResponse authResponse = AuthResponse.builder()
                .accessToken("jwt-access-token")
                .tokenType("Bearer")
                .expiresInSeconds(900)
                .user(UserResponse.builder()
                        .id(userId)
                        .email("alice@teamflow.dev")
                        .fullName("Alice Mercer")
                        .emailVerified(true)
                        .active(true)
                        .build())
                .build();

        when(authService.login(any(LoginRequest.class), any(), any()))
                .thenReturn(new AuthService.LoginResult(authResponse, "opaque-refresh-token"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alice@teamflow.dev",
                                  "password": "StrongPassword1"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("tf_refresh_token=opaque-refresh-token")))
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andExpect(jsonPath("$.data.accessToken").value("jwt-access-token"));
    }

    @Test
    void refreshRejectsUntrustedOriginAndRotatesForValidCookie() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", "https://evil.example.com")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, "old-token")))
                .andExpect(status().isForbidden());

        AuthResponse refreshed = AuthResponse.builder()
                .accessToken("new-jwt-access-token")
                .tokenType("Bearer")
                .expiresInSeconds(900)
                .user(UserResponse.builder().id(UUID.randomUUID()).email("alice@teamflow.dev").build())
                .build();

        when(authService.refresh(any(), any(), any()))
                .thenReturn(new AuthService.LoginResult(refreshed, "new-opaque-refresh"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", "http://localhost:5173")
                        .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, "old-token")))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("tf_refresh_token=new-opaque-refresh")))
                .andExpect(jsonPath("$.data.accessToken").value("new-jwt-access-token"));
    }

    @Test
    void usersMeRequiresValidJwtBearerToken() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        UUID userId = UUID.randomUUID();
        User activeUser = User.builder()
                .email("alice@teamflow.dev")
                .passwordHash("hash")
                .fullName("Alice Mercer")
                .active(true)
                .build();
        activeUser.setId(userId);

        when(jwtService.parseAndValidate("valid-jwt"))
                .thenReturn(Optional.of(new AuthenticatedUser(userId, "alice@teamflow.dev", "Alice Mercer")));
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(userService.getCurrentUser(userId)).thenReturn(UserResponse.builder()
                .id(userId)
                .email("alice@teamflow.dev")
                .fullName("Alice Mercer")
                .emailVerified(true)
                .active(true)
                .build());

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer valid-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("alice@teamflow.dev"));
    }
}
