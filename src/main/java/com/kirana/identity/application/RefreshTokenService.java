package com.kirana.identity.application;

import com.kirana.common.exception.ApplicationException;
import com.kirana.common.security.JwtProperties;
import com.kirana.identity.domain.RefreshToken;
import com.kirana.identity.domain.UserAccount;
import com.kirana.identity.domain.UserStatus;
import com.kirana.identity.infrastructure.RefreshTokenRepository;
import com.kirana.shop.domain.Shop;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final RefreshTokenRepository refreshTokens;
    private final JwtProperties jwtProperties;
    private final Clock clock;

    public record RotatedRefreshToken(UserAccount user, UUID shopId, String refreshToken) {}

    public RefreshTokenService(RefreshTokenRepository refreshTokens, JwtProperties jwtProperties, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.jwtProperties = jwtProperties;
        this.clock = clock;
    }

    @Transactional
    public String issue(UserAccount user, Shop shop) {
        Instant now = clock.instant();
        return createAndSave(user, shop, now).rawToken();
    }

    @Transactional(noRollbackFor = ApplicationException.class)
    public RotatedRefreshToken rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw invalidRefreshToken("Refresh token is required.");
        }
        Instant now = clock.instant();
        RefreshToken existing = refreshTokens.findByTokenHash(hashToken(rawToken.trim()))
                .orElseThrow(() -> invalidRefreshToken("Refresh token is invalid."));

        UserAccount user = existing.getUser();
        if (existing.isRevoked()) {
            // Reuse of a rotated/revoked token invalidates the user's active refresh family.
            refreshTokens.revokeAllActiveByUserId(user.getId(), now);
            throw new ApplicationException("REFRESH_TOKEN_REVOKED", "Refresh token has been revoked. Please sign in again.", HttpStatus.UNAUTHORIZED);
        }
        if (existing.isExpired(now)) {
            existing.revoke(now, null);
            throw new ApplicationException("REFRESH_TOKEN_EXPIRED", "Session has expired. Please sign in again.", HttpStatus.UNAUTHORIZED);
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            existing.revoke(now, null);
            throw new ApplicationException("USER_INACTIVE", "This user account is inactive.", HttpStatus.UNAUTHORIZED);
        }

        Shop shop = existing.getShop();
        IssuedToken replacement = createAndSave(user, shop, now);
        existing.revoke(now, replacement.entity().getId());
        return new RotatedRefreshToken(user, shop == null ? null : shop.getId(), replacement.rawToken());
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        Instant now = clock.instant();
        refreshTokens.findByTokenHash(hashToken(rawToken.trim()))
                .filter(token -> !token.isRevoked())
                .ifPresent(token -> token.revoke(now, null));
    }

    @Transactional
    public void revokeAllForUser(UUID userId) {
        if (userId == null) return;
        refreshTokens.revokeAllActiveByUserId(userId, clock.instant());
    }

    private IssuedToken createAndSave(UserAccount user, Shop shop, Instant now) {
        String rawToken = createRawToken();
        RefreshToken entity = refreshTokens.save(new RefreshToken(
                user,
                shop,
                hashToken(rawToken),
                now.plusSeconds(jwtProperties.refreshTokenTtlSeconds()),
                now
        ));
        return new IssuedToken(entity, rawToken);
    }

    private static ApplicationException invalidRefreshToken(String message) {
        return new ApplicationException("INVALID_REFRESH_TOKEN", message, HttpStatus.UNAUTHORIZED);
    }

    private static String createRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hashToken(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private record IssuedToken(RefreshToken entity, String rawToken) {}
}
