package com.teamflow.auth;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.util.TokenHashUtils;
import com.teamflow.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private RefreshTokenService refreshTokenService;

    @BeforeEach
    void setUp() {
        AuthProperties props = new AuthProperties();
        props.setRefreshTokenExpirationDays(7);
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, props);
    }

    @Test
    void issueNewSessionStoresSha256HashInsteadOfRawToken() {
        User user = buildUser();
        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(inv -> {
                    RefreshToken rt = inv.getArgument(0);
                    rt.setId(UUID.randomUUID());
                    return rt;
                });

        RefreshTokenService.IssuedRefreshToken issued =
                refreshTokenService.issueNewSession(user, "Chrome", "127.0.0.1");

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());

        RefreshToken persisted = captor.getValue();
        assertThat(persisted.getTokenHash()).isEqualTo(TokenHashUtils.sha256Hex(issued.rawToken()));
        assertThat(persisted.getTokenHash()).isNotEqualTo(issued.rawToken());
        assertThat(persisted.getTokenFamilyId()).isNotNull();
    }

    @Test
    void rotateTokenRevokesOldTokenAndLinksReplacementInSameFamily() {
        User user = buildUser();
        UUID familyId = UUID.randomUUID();
        String rawOld = "raw-refresh-token-value";
        RefreshToken existing = RefreshToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .tokenFamilyId(familyId)
                .tokenHash(TokenHashUtils.sha256Hex(rawOld))
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        when(refreshTokenRepository.findByTokenHashWithUser(existing.getTokenHash()))
                .thenReturn(Optional.of(existing));
        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        RefreshTokenService.IssuedRefreshToken rotated =
                refreshTokenService.rotateToken(rawOld, "Chrome", "127.0.0.1");

        assertThat(rotated.rawToken()).isNotEqualTo(rawOld);
        assertThat(rotated.entity().getTokenFamilyId()).isEqualTo(familyId);
        assertThat(existing.getRevokedAt()).isNotNull();
        assertThat(existing.getReplacedByHash()).isEqualTo(rotated.entity().getTokenHash());
    }

    @Test
    void reuseOfAlreadyRotatedTokenRevokesEntireTokenFamily() {
        User user = buildUser();
        UUID familyId = UUID.randomUUID();
        String rawReused = "reused-refresh-token";
        RefreshToken alreadyRotated = RefreshToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .tokenFamilyId(familyId)
                .tokenHash(TokenHashUtils.sha256Hex(rawReused))
                .expiresAt(Instant.now().plusSeconds(3600))
                .revokedAt(Instant.now().minusSeconds(30))
                .replacedByHash("newer-hash")
                .build();

        when(refreshTokenRepository.findByTokenHashWithUser(alreadyRotated.getTokenHash()))
                .thenReturn(Optional.of(alreadyRotated));

        assertThatThrownBy(() -> refreshTokenService.rotateToken(rawReused, "Attacker", "10.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("reuse detected");

        verify(refreshTokenRepository).revokeFamily(eq(familyId), any(Instant.class));
    }

    private User buildUser() {
        User user = User.builder()
                .email("bob@teamflow.dev")
                .passwordHash("hash")
                .fullName("Bob Builder")
                .active(true)
                .build();
        user.setId(UUID.randomUUID());
        return user;
    }
}
