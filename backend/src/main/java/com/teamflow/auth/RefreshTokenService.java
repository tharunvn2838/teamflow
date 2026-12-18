package com.teamflow.auth;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.util.TokenHashUtils;
import com.teamflow.user.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Manages persisted refresh tokens with rotation and token-family reuse detection.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthProperties authProperties;

    public record IssuedRefreshToken(String rawToken, RefreshToken entity) {
    }

    @Transactional
    public IssuedRefreshToken issueNewSession(User user, String userAgent, String ipAddress) {
        UUID familyId = UUID.randomUUID();
        return createTokenInFamily(user, familyId, userAgent, ipAddress);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public IssuedRefreshToken rotateToken(String rawToken, String userAgent, String ipAddress) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BusinessException("Refresh token is missing", HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN");
        }

        String tokenHash = TokenHashUtils.sha256Hex(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHashWithUser(tokenHash)
                .orElseThrow(() -> new BusinessException(
                        "Invalid refresh token", HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN"));

        Instant now = Instant.now();

        if (existing.isRevoked() || existing.getReplacedByHash() != null) {
            // Token reuse indicates potential theft: revoke the entire token family immediately.
            int revokedCount = refreshTokenRepository.revokeFamily(existing.getTokenFamilyId(), now);
            log.warn("Refresh token reuse detected for userId={} familyId={}; revoked {} tokens",
                    existing.getUser().getId(), existing.getTokenFamilyId(), revokedCount);
            throw new BusinessException(
                    "Refresh token reuse detected. Session has been revoked.",
                    HttpStatus.UNAUTHORIZED,
                    "REFRESH_TOKEN_REUSE_DETECTED");
        }

        if (existing.isExpired(now)) {
            existing.setRevokedAt(now);
            refreshTokenRepository.save(existing);
            throw new BusinessException(
                    "Refresh token has expired", HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_EXPIRED");
        }

        User user = existing.getUser();
        if (!user.isActive()) {
            refreshTokenRepository.revokeAllForUser(user.getId(), now);
            throw new BusinessException(
                    "Account is deactivated", HttpStatus.UNAUTHORIZED, "ACCOUNT_DISABLED");
        }

        IssuedRefreshToken replacement = createTokenInFamily(
                user, existing.getTokenFamilyId(), userAgent, ipAddress);
        existing.setRevokedAt(now);
        existing.setReplacedByHash(replacement.entity().getTokenHash());
        refreshTokenRepository.save(existing);

        return replacement;
    }

    @Transactional
    public void revokeByRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = TokenHashUtils.sha256Hex(rawToken);
        refreshTokenRepository.findByTokenHashWithUser(tokenHash).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevokedAt(Instant.now());
                refreshTokenRepository.save(token);
            }
        });
    }

    @Transactional
    public int revokeAllForUser(UUID userId) {
        return refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> listActiveSessions(UUID userId, String currentRawToken) {
        String currentHash = (currentRawToken != null && !currentRawToken.isBlank())
                ? TokenHashUtils.sha256Hex(currentRawToken)
                : null;
        return refreshTokenRepository
                .findAllByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(userId, Instant.now())
                .stream()
                .map(rt -> SessionResponse.builder()
                        .id(rt.getId())
                        .userAgent(rt.getUserAgent())
                        .ipAddress(rt.getIpAddress())
                        .createdAt(rt.getCreatedAt())
                        .expiresAt(rt.getExpiresAt())
                        .current(currentHash != null && currentHash.equals(rt.getTokenHash()))
                        .build())
                .toList();
    }

    @Transactional
    public void revokeSession(UUID userId, UUID sessionId) {
        RefreshToken token = refreshTokenRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new BusinessException(
                        "Session not found", HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND"));
        if (!token.isRevoked()) {
            token.setRevokedAt(Instant.now());
            refreshTokenRepository.save(token);
        }
    }

    private IssuedRefreshToken createTokenInFamily(
            User user, UUID familyId, String userAgent, String ipAddress) {
        String rawToken = TokenHashUtils.generateOpaqueToken();
        String tokenHash = TokenHashUtils.sha256Hex(rawToken);
        Instant expiresAt = Instant.now().plus(authProperties.getRefreshTokenExpirationDays(), ChronoUnit.DAYS);

        RefreshToken entity = RefreshToken.builder()
                .user(user)
                .tokenFamilyId(familyId)
                .tokenHash(tokenHash)
                .expiresAt(expiresAt)
                .userAgent(truncate(userAgent, 500))
                .ipAddress(truncate(ipAddress, 64))
                .build();

        RefreshToken saved = refreshTokenRepository.save(entity);
        return new IssuedRefreshToken(rawToken, saved);
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
