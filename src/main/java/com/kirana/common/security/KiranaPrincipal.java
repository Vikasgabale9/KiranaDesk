package com.kirana.common.security;

import java.util.Set;
import java.util.UUID;

/** Verified user identity and active shop context for one request. */
public record KiranaPrincipal(UUID userId, UUID activeShopId, Set<String> roles, boolean mustChangePassword, int tokenVersion) {
    public KiranaPrincipal(UUID userId, UUID activeShopId, Set<String> roles) { this(userId,activeShopId,roles,false,0); }
    public KiranaPrincipal(UUID userId, UUID activeShopId, Set<String> roles, boolean mustChangePassword) { this(userId,activeShopId,roles,mustChangePassword,0); }
    public KiranaPrincipal {
        if (userId == null) throw new IllegalArgumentException("userId is required");
        if (tokenVersion < 0) throw new IllegalArgumentException("tokenVersion must not be negative");
        roles = roles == null ? Set.of() : Set.copyOf(roles);
    }
}
