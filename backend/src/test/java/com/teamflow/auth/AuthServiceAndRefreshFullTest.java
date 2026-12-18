package com.teamflow.auth;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.util.TokenHashUtils;
import com.teamflow.user.User;
import com.teamflow.user.UserMapper;
import com.teamflow.user.UserRepository;
import com.teamflow.user.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceAndRefreshFullTest {

    @Mock private UserRepository userRepository;
    @Mock private EmailVerificationTokenRepository verificationTokenRepository;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private JwtService jwtService;
    @Mock private EmailService emailService;
    @Mock private UserMapper userMapper;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private AuthProperties props;
    private RefreshTokenService refreshTokenService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        props = new AuthProperties();
        props.setFrontendBaseUrl("http://localhost:5173");
        props.setDevLogLinks(true);
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, props);
        authService = new AuthService(
                userRepository, verificationTokenRepository, passwordResetTokenRepository,
                passwordEncoder, jwtService, refreshTokenService, emailService, userMapper, props);
    }

    @Test
    void handlesVerifyEmailResendForgotAndResetPasswordFlows() {
        User user = User.builder()
                .email("alex@teamflow.local")
                .fullName("Alex")
                .passwordHash(passwordEncoder.encode("OldPass123!"))
                .emailVerified(false)
                .active(true)
                .build();
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);

        // Resend verification only sends for active & unverified users
        when(userRepository.findByEmailIgnoreCase("alex@teamflow.local")).thenReturn(Optional.of(user));
        ResendVerificationRequest resendReq = new ResendVerificationRequest();
        resendReq.setEmail(" ALEX@teamflow.local ");
        authService.resendVerification(resendReq);
        verify(verificationTokenRepository).save(any(EmailVerificationToken.class));
        verify(emailService).sendVerificationEmail(eq("alex@teamflow.local"), eq("Alex"), any());

        // Expired verification token rejected cleanly
        String expiredRaw = "expired-tok";
        EmailVerificationToken expired = EmailVerificationToken.builder()
                .user(user)
                .tokenHash(TokenHashUtils.sha256Hex(expiredRaw))
                .expiresAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .build();
        when(verificationTokenRepository.findByTokenHashWithUser(expired.getTokenHash()))
                .thenReturn(Optional.of(expired));
        VerifyEmailRequest verifyReq = new VerifyEmailRequest();
        verifyReq.setToken(expiredRaw);
        assertThatThrownBy(() -> authService.verifyEmail(verifyReq))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        // Valid verification token marks user verified
        String validRaw = "valid-tok";
        EmailVerificationToken valid = EmailVerificationToken.builder()
                .user(user)
                .tokenHash(TokenHashUtils.sha256Hex(validRaw))
                .expiresAt(Instant.now().plus(2, ChronoUnit.HOURS))
                .build();
        when(verificationTokenRepository.findByTokenHashWithUser(valid.getTokenHash()))
                .thenReturn(Optional.of(valid));
        verifyReq.setToken(validRaw);
        authService.verifyEmail(verifyReq);
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(valid.getUsedAt()).isNotNull();

        // Forgot password prevents account enumeration on unknown emails
        ForgotPasswordRequest forgotUnknown = new ForgotPasswordRequest();
        forgotUnknown.setEmail("nobody@teamflow.local");
        when(userRepository.findByEmailIgnoreCase("nobody@teamflow.local")).thenReturn(Optional.empty());
        authService.forgotPassword(forgotUnknown);
        verify(passwordResetTokenRepository, never()).save(any());

        // Forgot password issues token for active user
        ForgotPasswordRequest forgotKnown = new ForgotPasswordRequest();
        forgotKnown.setEmail("alex@teamflow.local");
        authService.forgotPassword(forgotKnown);
        verify(passwordResetTokenRepository).save(any(PasswordResetToken.class));
        verify(emailService).sendPasswordResetEmail(eq("alex@teamflow.local"), eq("Alex"), any());

        // Reset password updates hash and revokes all active refresh sessions
        String resetRaw = "reset-raw";
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .user(user)
                .tokenHash(TokenHashUtils.sha256Hex(resetRaw))
                .expiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                .build();
        when(passwordResetTokenRepository.findByTokenHashWithUser(resetToken.getTokenHash()))
                .thenReturn(Optional.of(resetToken));
        ResetPasswordRequest resetReq = new ResetPasswordRequest();
        resetReq.setToken(resetRaw);
        resetReq.setNewPassword("NewStrong99!");
        authService.resetPassword(resetReq);
        assertThat(passwordEncoder.matches("NewStrong99!", user.getPasswordHash())).isTrue();
        verify(refreshTokenRepository).revokeAllForUser(eq(userId), any());
    }

    @Test
    void enforcesLoginLogoutRefreshAndSessionRevocationInvariants() {
        User user = User.builder()
                .email("sam@teamflow.local")
                .fullName("Sam")
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .emailVerified(true)
                .active(true)
                .build();
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);

        when(userRepository.findByEmailIgnoreCase("sam@teamflow.local")).thenReturn(Optional.of(user));
        when(jwtService.generateAccessToken(user)).thenReturn("jwt-1", "jwt-2");
        when(jwtService.getAccessTokenExpirationSeconds()).thenReturn(900L);
        when(userMapper.toResponse(user)).thenReturn(UserResponse.builder().id(userId).email("sam@teamflow.local").build());
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> {
            RefreshToken t = inv.getArgument(0);
            if (t.getId() == null) ReflectionTestUtils.setField(t, "id", UUID.randomUUID());
            return t;
        });

        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail("sam@teamflow.local");
        loginReq.setPassword("Secret123!");
        AuthService.LoginResult login = authService.login(loginReq, "JUnitAgent", "127.0.0.1");
        assertThat(login.authResponse().getAccessToken()).isEqualTo("jwt-1");
        assertThat(login.rawRefreshToken()).isNotBlank();

        // Wrong password returns 401
        loginReq.setPassword("WrongPass!");
        assertThatThrownBy(() -> authService.login(loginReq, "UA", "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.UNAUTHORIZED);

        // Disabled user returns 403
        user.setActive(false);
        loginReq.setPassword("Secret123!");
        assertThatThrownBy(() -> authService.login(loginReq, "UA", "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.FORBIDDEN);

        // Session listing marks current session & revoke enforces ownership
        user.setActive(true);
        RefreshToken activeSess = RefreshToken.builder()
                .user(user)
                .tokenFamilyId(UUID.randomUUID())
                .tokenHash(TokenHashUtils.sha256Hex("curr-raw"))
                .expiresAt(Instant.now().plus(5, ChronoUnit.DAYS))
                .userAgent("Chrome")
                .ipAddress("10.0.0.1")
                .build();
        UUID sessId = UUID.randomUUID();
        ReflectionTestUtils.setField(activeSess, "id", sessId);

        when(refreshTokenRepository.findAllByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(eq(userId), any()))
                .thenReturn(List.of(activeSess));
        List<SessionResponse> sessions = refreshTokenService.listActiveSessions(userId, "curr-raw");
        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).isCurrent()).isTrue();

        when(refreshTokenRepository.findByIdAndUserId(sessId, userId)).thenReturn(Optional.of(activeSess));
        refreshTokenService.revokeSession(userId, sessId);
        assertThat(activeSess.isRevoked()).isTrue();

        // Logout revokes token safely
        when(refreshTokenRepository.findByTokenHashWithUser(TokenHashUtils.sha256Hex("curr-raw")))
                .thenReturn(Optional.of(activeSess));
        authService.logout("curr-raw");

        // Non-existent session throws 404
        UUID unknownId = UUID.randomUUID();
        when(refreshTokenRepository.findByIdAndUserId(unknownId, userId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> refreshTokenService.revokeSession(userId, unknownId))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void emailServiceSupportsSmtpDispatchAndDevFallbackWithoutCrashing() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> emptyProvider = mock(ObjectProvider.class);
        when(emptyProvider.getIfAvailable()).thenReturn(null);
        EmailService devMailer = new EmailService(emptyProvider, props);
        ReflectionTestUtils.setField(devMailer, "mailHost", "");
        devMailer.sendVerificationEmail("alex@teamflow.local", "Alex", "raw-v");
        devMailer.sendPasswordResetEmail("alex@teamflow.local", "Alex", "raw-r");
        devMailer.sendWorkspaceInvitationEmail("alex@teamflow.local", "Acme", "Priya", "MEMBER", "raw-i", 7);
        devMailer.sendNotificationEmail("alex@teamflow.local", "Task Assigned", "You were assigned CORE-1", "/projects/1");

        JavaMailSender smtpSender = mock(JavaMailSender.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> smtpProvider = mock(ObjectProvider.class);
        when(smtpProvider.getIfAvailable()).thenReturn(smtpSender);
        EmailService smtpMailer = new EmailService(smtpProvider, props);
        ReflectionTestUtils.setField(smtpMailer, "mailHost", "smtp.teamflow.local");
        ReflectionTestUtils.setField(smtpMailer, "fromAddress", "no-reply@teamflow.local");
        smtpMailer.sendNotificationEmail("alex@teamflow.local", "Hello", "Body", null);
        verify(smtpSender).send(any(SimpleMailMessage.class));
    }
}
