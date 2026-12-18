package com.teamflow.auth;

import com.teamflow.common.dto.ApiResponse;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.user.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * REST endpoints for authentication, token rotation, verification, password reset, and sessions.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Registration, login, JWT/refresh token lifecycle, and password recovery")
public class AuthController {

    public static final String REFRESH_COOKIE_NAME = "tf_refresh_token";
    private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final RateLimitService rateLimitService;
    private final AuthProperties authProperties;

    @Value("${app.cors.allowed-origins:http://localhost:5173}")
    private String allowedOriginsRaw;

    @PostMapping("/register")
    @Operation(summary = "Register a new TeamFlow user account")
    public ResponseEntity<ApiResponse<UserResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.checkAuthLimit("register", resolveClientIp(httpRequest));
        UserResponse created = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Registration successful. Please verify your email address.", created));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user and issue JWT access token + HttpOnly refresh cookie")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        rateLimitService.checkLoginLimit(resolveClientIp(httpRequest));
        AuthService.LoginResult result = authService.login(
                request,
                httpRequest.getHeader(HttpHeaders.USER_AGENT),
                resolveClientIp(httpRequest));
        addRefreshCookie(httpResponse, result.rawRefreshToken(),
                Duration.ofDays(authProperties.getRefreshTokenExpirationDays()));
        return ResponseEntity.ok(ApiResponse.ok("Login successful", result.authResponse()));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate HttpOnly refresh token and issue a fresh JWT access token")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        validateOriginIfPresent(httpRequest);
        String rawRefreshToken = extractRefreshCookie(httpRequest);
        try {
            AuthService.LoginResult result = authService.refresh(
                    rawRefreshToken,
                    httpRequest.getHeader(HttpHeaders.USER_AGENT),
                    resolveClientIp(httpRequest));
            addRefreshCookie(httpResponse, result.rawRefreshToken(),
                    Duration.ofDays(authProperties.getRefreshTokenExpirationDays()));
            return ResponseEntity.ok(ApiResponse.ok("Token refreshed", result.authResponse()));
        } catch (BusinessException ex) {
            clearRefreshCookie(httpResponse);
            throw ex;
        }
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke current refresh session and clear HttpOnly refresh cookie")
    public ResponseEntity<ApiResponse<Void>> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        validateOriginIfPresent(httpRequest);
        String rawRefreshToken = extractRefreshCookie(httpRequest);
        authService.logout(rawRefreshToken);
        clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(ApiResponse.ok("Logged out successfully", null));
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify email address using single-use verification token")
    public ResponseEntity<ApiResponse<Void>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.checkAuthLimit("verify-email", resolveClientIp(httpRequest));
        authService.verifyEmail(request);
        return ResponseEntity.ok(ApiResponse.ok("Email verified successfully", null));
    }

    @PostMapping("/resend-verification")
    @Operation(summary = "Resend email verification link (enumeration-safe)")
    public ResponseEntity<ApiResponse<Void>> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.checkAuthLimit("resend-verification", resolveClientIp(httpRequest));
        authService.resendVerification(request);
        return ResponseEntity.ok(ApiResponse.ok(
                "If an unverified account exists for that email, a verification link has been sent.",
                null));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a password reset link (enumeration-safe)")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        rateLimitService.checkAuthLimit("forgot-password", resolveClientIp(httpRequest));
        authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(
                "If an account with that email exists, a password reset link has been sent.",
                null));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Reset password with single-use reset token and revoke active sessions")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        rateLimitService.checkAuthLimit("reset-password", resolveClientIp(httpRequest));
        authService.resetPassword(request);
        clearRefreshCookie(httpResponse);
        return ResponseEntity.ok(ApiResponse.ok("Password reset successfully", null));
    }

    @GetMapping("/sessions")
    @Operation(summary = "List active refresh sessions for the authenticated user",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ApiResponse<List<SessionResponse>>> listSessions(
            @AuthenticationPrincipal AuthenticatedUser principal,
            HttpServletRequest httpRequest) {
        String currentRawToken = extractRefreshCookie(httpRequest);
        List<SessionResponse> sessions =
                refreshTokenService.listActiveSessions(principal.userId(), currentRawToken);
        return ResponseEntity.ok(ApiResponse.ok(sessions));
    }

    @DeleteMapping("/sessions/{sessionId}")
    @Operation(summary = "Revoke an active refresh session owned by the authenticated user",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ApiResponse<Void>> revokeSession(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID sessionId) {
        refreshTokenService.revokeSession(principal.userId(), sessionId);
        return ResponseEntity.ok(ApiResponse.ok("Session revoked", null));
    }

    private void addRefreshCookie(HttpServletResponse response, String token, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(authProperties.isCookieSecure())
                .sameSite(authProperties.getCookieSameSite())
                .path(REFRESH_COOKIE_PATH)
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        addRefreshCookie(response, "", Duration.ZERO);
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(c -> REFRESH_COOKIE_NAME.equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    private void validateOriginIfPresent(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin == null || origin.isBlank()) {
            return;
        }
        List<String> allowed = Arrays.stream(allowedOriginsRaw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        if (!allowed.contains(origin.trim())) {
            throw new BusinessException(
                    "Untrusted request origin", HttpStatus.FORBIDDEN, "INVALID_ORIGIN");
        }
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
