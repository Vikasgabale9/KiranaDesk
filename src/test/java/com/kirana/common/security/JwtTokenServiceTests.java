package com.kirana.common.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTests {

    private static final String SECRET = "local-test-secret-that-is-at-least-32-bytes-long-123456";

    @Test
    void issuedTokenCanBeParsedWithIdentityRolesAndShop() {
        JwtTokenService service = service(SECRET, Clock.fixed(Instant.parse("2026-12-25T10:00:00Z"), ZoneOffset.UTC));
        UUID userId = UUID.randomUUID();
        UUID shopId = UUID.randomUUID();

        String token = service.issueAccessToken(userId, shopId, Set.of("OWNER", "STAFF"));
        KiranaPrincipal principal = service.parseAccessToken(token);

        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.activeShopId()).isEqualTo(shopId);
        assertThat(principal.roles()).containsExactlyInAnyOrder("OWNER", "STAFF");
    }

    @Test
    void tokenWithoutShopCanBeParsed() {
        JwtTokenService service = service(SECRET, Clock.systemUTC());
        UUID userId = UUID.randomUUID();

        KiranaPrincipal principal = service.parseAccessToken(
                service.issueAccessToken(userId, null, Set.of("STAFF"))
        );

        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.activeShopId()).isNull();
    }


    @Test
    void tokenVersionIsPreservedAndCanBeUsedForRevocation() {
        JwtTokenService service = service(SECRET, Clock.systemUTC());
        UUID userId = UUID.randomUUID();
        String token = service.issueAccessToken(userId, null, Set.of(), 7);
        KiranaPrincipal principal = service.parseAccessToken(token);
        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.tokenVersion()).isEqualTo(7);
        assertThat(principal.roles()).isEmpty();
    }

    @Test
    void expiredTokenIsRejected() {
        Instant issuedAt = Instant.parse("2026-12-25T10:00:00Z");
        JwtTokenService issuer = service(SECRET, Clock.fixed(issuedAt, ZoneOffset.UTC));
        String token = issuer.issueAccessToken(UUID.randomUUID(), null, Set.of("OWNER"));
        JwtTokenService verifier = service(SECRET, Clock.fixed(issuedAt.plus(Duration.ofHours(1)), ZoneOffset.UTC));

        assertThatThrownBy(() -> verifier.parseAccessToken(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithDifferentSecretIsRejected() {
        JwtTokenService issuer = service(SECRET, Clock.systemUTC());
        JwtTokenService verifier = service(SECRET + "different", Clock.systemUTC());
        String token = issuer.issueAccessToken(UUID.randomUUID(), null, Set.of("OWNER"));

        assertThatThrownBy(() -> verifier.parseAccessToken(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void tokenWithWrongIssuerIsRejected() {
        JwtTokenService issuer = service(SECRET, Clock.systemUTC());
        JwtTokenService verifier = new JwtTokenService(
                new JwtProperties(SECRET, "different-issuer", 900), Clock.systemUTC()
        );
        String token = issuer.issueAccessToken(UUID.randomUUID(), null, Set.of("OWNER"));

        assertThatThrownBy(() -> verifier.parseAccessToken(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void unsupportedRoleCannotBeIssued() {
        JwtTokenService service = service(SECRET, Clock.systemUTC());

        assertThatThrownBy(() -> service.issueAccessToken(UUID.randomUUID(), null, Set.of("ADMIN")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private JwtTokenService service(String secret, Clock clock) {
        return new JwtTokenService(new JwtProperties(secret, "kirana-test", 900), clock);
    }
}
