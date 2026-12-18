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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private EmailVerificationTokenRepository verificationTokenRepository;
    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock
    private JwtService jwtService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private EmailService emailService;
    @Mock
    private UserMapper userMapper;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private AuthService authService;

    @BeforeEach
    void setUp() {
        AuthProperties props = new AuthProperties();
        authService = new AuthService(
                userRepository,
                verificationTokenRepository,
                passwordResetTokenRepository,
                passwordEncoder,
                jwtService,
                refreshTokenService,
                emailService,
                userMapper,
                props);
    }

    @Test
    void registerHashesPasswordWithBcryptAndNormalizesEmail() {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("  Jane Doe  ");
        req.setEmail("  Jane.Doe@TeamFlow.DEV ");
        req.setPassword("SecurePass1");

        when(userRepository.existsByEmailIgnoreCase("jane.doe@teamflow.dev")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(userMapper.toResponse(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            return UserResponse.builder().id(u.getId()).email(u.getEmail()).fullName(u.getFullName()).build();
        });

        UserResponse res = authService.register(req);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User saved = userCaptor.getValue();

        assertThat(saved.getEmail()).isEqualTo("jane.doe@teamflow.dev");
        assertThat(saved.getFullName()).isEqualTo("Jane Doe");
        assertThat(saved.getPasswordHash()).startsWith("$2");
        assertThat(passwordEncoder.matches("SecurePass1", saved.getPasswordHash())).isTrue();
        assertThat(res.getEmail()).isEqualTo("jane.doe@teamflow.dev");
        verify(emailService).sendVerificationEmail(eq("jane.doe@teamflow.dev"), eq("Jane Doe"), any());
    }

    @Test
    void registerRejectsDuplicateEmailWithConflict() {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Jane");
        req.setEmail("jane@teamflow.dev");
        req.setPassword("SecurePass1");

        when(userRepository.existsByEmailIgnoreCase("jane@teamflow.dev")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void loginRejectsInvalidPasswordWithUnauthorized() {
        User user = User.builder()
                .email("jane@teamflow.dev")
                .passwordHash(passwordEncoder.encode("CorrectPass1"))
                .fullName("Jane")
                .active(true)
                .build();
        user.setId(UUID.randomUUID());

        when(userRepository.findByEmailIgnoreCase("jane@teamflow.dev")).thenReturn(Optional.of(user));

        LoginRequest req = new LoginRequest();
        req.setEmail("jane@teamflow.dev");
        req.setPassword("WrongPass1");

        assertThatThrownBy(() -> authService.login(req, "Chrome", "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void forgotPasswordIsSilentWhenEmailDoesNotExist() {
        when(userRepository.findByEmailIgnoreCase("missing@teamflow.dev")).thenReturn(Optional.empty());

        ForgotPasswordRequest req = new ForgotPasswordRequest();
        req.setEmail("missing@teamflow.dev");

        authService.forgotPassword(req);

        verify(passwordResetTokenRepository, never()).save(any());
        verify(emailService, never()).sendPasswordResetEmail(any(), any(), any());
    }

    @Test
    void resetPasswordUpdatesHashMarksTokenUsedAndRevokesAllSessions() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .email("jane@teamflow.dev")
                .passwordHash(passwordEncoder.encode("OldPass123"))
                .fullName("Jane")
                .active(true)
                .build();
        user.setId(userId);

        String rawToken = "valid-reset-token";
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .tokenHash(TokenHashUtils.sha256Hex(rawToken))
                .expiresAt(Instant.now().plusSeconds(600))
                .build();

        when(passwordResetTokenRepository.findByTokenHashWithUser(resetToken.getTokenHash()))
                .thenReturn(Optional.of(resetToken));

        ResetPasswordRequest req = new ResetPasswordRequest();
        req.setToken(rawToken);
        req.setNewPassword("NewSecurePass9");

        authService.resetPassword(req);

        assertThat(resetToken.getUsedAt()).isNotNull();
        assertThat(passwordEncoder.matches("NewSecurePass9", user.getPasswordHash())).isTrue();
        verify(refreshTokenService).revokeAllForUser(userId);
    }
}
