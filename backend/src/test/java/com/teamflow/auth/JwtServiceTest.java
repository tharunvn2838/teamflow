package com.teamflow.auth;

import com.teamflow.user.User;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "unit-test-256-bit-signing-secret-key-at-least-32-bytes";

    @Test
    void rejectsBlankOrShortJwtSecret() {
        AuthProperties blankProps = new AuthProperties();
        blankProps.setJwtSecret("   ");
        assertThatThrownBy(() -> new JwtService(blankProps))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        AuthProperties shortProps = new AuthProperties();
        shortProps.setJwtSecret("too-short");
        assertThatThrownBy(() -> new JwtService(shortProps))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void generatesAndValidatesAccessToken() {
        AuthProperties props = new AuthProperties();
        props.setJwtSecret(TEST_SECRET);
        props.setAccessTokenExpirationMs(60_000L);

        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneOffset.UTC);
        JwtService jwtService = new JwtService(props, fixedClock);

        User user = buildUser();
        String token = jwtService.generateAccessToken(user);

        Optional<AuthenticatedUser> parsed = jwtService.parseAndValidate(token);
        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(user.getId());
        assertThat(parsed.get().email()).isEqualTo("alice@teamflow.dev");
        assertThat(parsed.get().fullName()).isEqualTo("Alice Mercer");
    }

    @Test
    void rejectsExpiredAndTamperedTokens() {
        AuthProperties props = new AuthProperties();
        props.setJwtSecret(TEST_SECRET);
        props.setAccessTokenExpirationMs(5_000L);

        Instant issuedAt = Instant.parse("2026-12-14T10:00:00Z");
        JwtService issuer = new JwtService(props, Clock.fixed(issuedAt, ZoneOffset.UTC));
        String token = issuer.generateAccessToken(buildUser());

        // Tampered token
        String tampered = token.substring(0, token.length() - 4) + "abcd";
        assertThat(issuer.parseAndValidate(tampered)).isEmpty();

        // Expired token (+10 seconds > 5s TTL)
        JwtService laterVerifier = new JwtService(
                props, Clock.fixed(issuedAt.plusSeconds(10), ZoneOffset.UTC));
        assertThat(laterVerifier.parseAndValidate(token)).isEmpty();
    }

    private User buildUser() {
        User user = User.builder()
                .email("alice@teamflow.dev")
                .passwordHash("hashed")
                .fullName("Alice Mercer")
                .build();
        user.setId(UUID.randomUUID());
        return user;
    }
}
