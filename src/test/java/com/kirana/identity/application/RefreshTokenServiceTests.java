package com.kirana.identity.application;

import com.kirana.common.exception.ApplicationException;
import com.kirana.common.security.JwtProperties;
import com.kirana.identity.domain.RefreshToken;
import com.kirana.identity.domain.UserAccount;
import com.kirana.identity.infrastructure.RefreshTokenRepository;
import com.kirana.shop.domain.Shop;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RefreshTokenServiceTests {
    private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    void issueAndRotateReturnsNewTokenAndRevokesOldToken() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        JwtProperties props = new JwtProperties(SECRET, "kirana-test", 900, 604800);
        RefreshTokenService service = new RefreshTokenService(repository, props, clock);

        UserAccount user = new UserAccount("Owner", "owner@example.com", null, "hash", false);
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);
        Shop shop = new Shop("Kirana", null, null, null, "INR", "Asia/Kolkata", 4);
        UUID shopId = UUID.randomUUID();
        ReflectionTestUtils.setField(shop, "id", shopId);

        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken token = inv.getArgument(0);
            ReflectionTestUtils.setField(token, "id", UUID.randomUUID());
            return token;
        });

        String raw = service.issue(user, shop);
        assertThat(raw).isNotBlank();

        var savedCaptor = org.mockito.ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(savedCaptor.capture());
        RefreshToken issued = savedCaptor.getValue();
        assertThat(issued.getTokenHash()).hasSize(64).isNotEqualTo(raw);
        assertThat(issued.getExpiresAt()).isEqualTo(now.plusSeconds(604800));

        when(repository.findByTokenHash(issued.getTokenHash())).thenReturn(Optional.of(issued));
        RefreshTokenService.RotatedRefreshToken rotated = service.rotate(raw);

        assertThat(rotated.user()).isSameAs(user);
        assertThat(rotated.shopId()).isEqualTo(shopId);
        assertThat(rotated.refreshToken()).isNotBlank().isNotEqualTo(raw);
        assertThat(issued.isRevoked()).isTrue();
        assertThat(issued.getReplacedByTokenId()).isNotNull();
    }

    @Test
    void rotatingRevokedTokenRevokesAllUserTokensAndThrowsUnauthorized() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        JwtProperties props = new JwtProperties(SECRET, "kirana-test", 900, 604800);
        RefreshTokenService service = new RefreshTokenService(repository, props, clock);

        UserAccount user = new UserAccount("Owner", "owner@example.com", null, "hash", false);
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);

        RefreshToken revoked = new RefreshToken(user, null, "somehash", now.plusSeconds(3600), now.minusSeconds(60));
        revoked.revoke(now.minusSeconds(10), UUID.randomUUID());
        when(repository.findByTokenHash(any())).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> service.rotate("reused-token"))
                .isInstanceOf(ApplicationException.class)
                .satisfies(ex -> {
                    ApplicationException appEx = (ApplicationException) ex;
                    assertThat(appEx.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(appEx.getCode()).isEqualTo("REFRESH_TOKEN_REVOKED");
                });

        verify(repository).revokeAllActiveByUserId(userId, now);
    }

    @Test
    void rotatingExpiredTokenMarksItRevokedAndThrowsUnauthorized() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        JwtProperties props = new JwtProperties(SECRET, "kirana-test", 900, 604800);
        RefreshTokenService service = new RefreshTokenService(repository, props, clock);

        UserAccount user = new UserAccount("Owner", "owner@example.com", null, "hash", false);
        RefreshToken expired = new RefreshToken(user, null, "somehash", now.minusSeconds(1), now.minusSeconds(100));
        when(repository.findByTokenHash(any())).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.rotate("expired-token"))
                .isInstanceOf(ApplicationException.class)
                .satisfies(ex -> {
                    ApplicationException appEx = (ApplicationException) ex;
                    assertThat(appEx.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(appEx.getCode()).isEqualTo("REFRESH_TOKEN_EXPIRED");
                });

        assertThat(expired.isRevoked()).isTrue();
    }
}
