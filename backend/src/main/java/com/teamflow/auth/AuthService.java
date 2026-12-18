package com.teamflow.auth;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.util.TokenHashUtils;
import com.teamflow.user.User;
import com.teamflow.user.UserMapper;
import com.teamflow.user.UserRepository;
import com.teamflow.user.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * Core authentication use cases: registration, login, refresh rotation, logout,
 * email verification, and password reset.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final EmailVerificationTokenRepository verificationTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final EmailService emailService;
    private final UserMapper userMapper;
    private final AuthProperties authProperties;

    public record LoginResult(AuthResponse authResponse, String rawRefreshToken) {
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessException(
                    "An account with this email already exists",
                    HttpStatus.CONFLICT,
                    "EMAIL_ALREADY_EXISTS");
        }

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .emailVerified(false)
                .active(true)
                .build();

        User saved = userRepository.save(user);
        issueVerificationToken(saved);
        return userMapper.toResponse(saved);
    }

    /**
     * Authenticates a user without holding a database connection open across CPU-bound BCrypt hashing.
     * Read lookup and refresh-token persistence run in separate short transactions so HikariCP
     * pool connections are never starved during concurrent login bursts.
     */
    public LoginResult login(LoginRequest request, String userAgent, String ipAddress) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BusinessException(
                        "Invalid email or password",
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_CREDENTIALS"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BusinessException(
                    "Invalid email or password",
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS");
        }

        if (!user.isActive()) {
            throw new BusinessException(
                    "This account has been deactivated",
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_DISABLED");
        }

        String accessToken = jwtService.generateAccessToken(user);
        RefreshTokenService.IssuedRefreshToken refresh =
                refreshTokenService.issueNewSession(user, userAgent, ipAddress);

        AuthResponse response = AuthResponse.builder()
                .accessToken(accessToken)
                .tokenType("Bearer")
                .expiresInSeconds(jwtService.getAccessTokenExpirationSeconds())
                .user(userMapper.toResponse(user))
                .build();

        return new LoginResult(response, refresh.rawToken());
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public LoginResult refresh(String rawRefreshToken, String userAgent, String ipAddress) {
        RefreshTokenService.IssuedRefreshToken rotated =
                refreshTokenService.rotateToken(rawRefreshToken, userAgent, ipAddress);

        User user = rotated.entity().getUser();
        String accessToken = jwtService.generateAccessToken(user);

        AuthResponse response = AuthResponse.builder()
                .accessToken(accessToken)
                .tokenType("Bearer")
                .expiresInSeconds(jwtService.getAccessTokenExpirationSeconds())
                .user(userMapper.toResponse(user))
                .build();

        return new LoginResult(response, rotated.rawToken());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeByRawToken(rawRefreshToken);
    }

    @Transactional
    public void verifyEmail(VerifyEmailRequest request) {
        String tokenHash = TokenHashUtils.sha256Hex(request.getToken().trim());
        EmailVerificationToken token = verificationTokenRepository.findByTokenHashWithUser(tokenHash)
                .orElseThrow(() -> new BusinessException(
                        "Invalid or expired verification token",
                        HttpStatus.BAD_REQUEST,
                        "INVALID_VERIFICATION_TOKEN"));

        Instant now = Instant.now();
        if (token.getUsedAt() != null || token.getExpiresAt().isBefore(now)) {
            throw new BusinessException(
                    "Invalid or expired verification token",
                    HttpStatus.BAD_REQUEST,
                    "INVALID_VERIFICATION_TOKEN");
        }

        token.setUsedAt(now);
        verificationTokenRepository.save(token);

        User user = token.getUser();
        user.setEmailVerified(true);
        userRepository.save(user);
    }

    @Transactional
    public void resendVerification(ResendVerificationRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(user -> {
            if (user.isActive() && !user.isEmailVerified()) {
                issueVerificationToken(user);
            }
        });
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(user -> {
            if (!user.isActive()) {
                return;
            }
            Instant now = Instant.now();
            passwordResetTokenRepository.invalidatePendingTokensForUser(user.getId(), now);

            String rawToken = TokenHashUtils.generateOpaqueToken();
            PasswordResetToken resetToken = PasswordResetToken.builder()
                    .user(user)
                    .tokenHash(TokenHashUtils.sha256Hex(rawToken))
                    .expiresAt(now.plus(authProperties.getResetTokenExpirationMinutes(), ChronoUnit.MINUTES))
                    .build();
            passwordResetTokenRepository.save(resetToken);

            emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), rawToken);
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = TokenHashUtils.sha256Hex(request.getToken().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHashWithUser(tokenHash)
                .orElseThrow(() -> new BusinessException(
                        "Invalid or expired password reset token",
                        HttpStatus.BAD_REQUEST,
                        "INVALID_RESET_TOKEN"));

        Instant now = Instant.now();
        if (resetToken.getUsedAt() != null || resetToken.getExpiresAt().isBefore(now)) {
            throw new BusinessException(
                    "Invalid or expired password reset token",
                    HttpStatus.BAD_REQUEST,
                    "INVALID_RESET_TOKEN");
        }

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        // Revoke all existing sessions so stolen tokens cannot survive a password reset.
        refreshTokenService.revokeAllForUser(user.getId());
    }

    private void issueVerificationToken(User user) {
        Instant now = Instant.now();
        verificationTokenRepository.invalidatePendingTokensForUser(user.getId(), now);

        String rawToken = TokenHashUtils.generateOpaqueToken();
        EmailVerificationToken token = EmailVerificationToken.builder()
                .user(user)
                .tokenHash(TokenHashUtils.sha256Hex(rawToken))
                .expiresAt(now.plus(authProperties.getVerificationTokenExpirationHours(), ChronoUnit.HOURS))
                .build();
        verificationTokenRepository.save(token);

        emailService.sendVerificationEmail(user.getEmail(), user.getFullName(), rawToken);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
