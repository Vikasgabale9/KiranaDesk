package com.kirana.common.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Enforces the active shop context before a shop-owned record is accessed. */
@Component
public class ShopScopeGuard {

    public UUID requireActiveShopId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof KiranaPrincipal principal)
                || principal.activeShopId() == null) {
            throw new AccessDeniedException("An active shop context is required");
        }
        return principal.activeShopId();
    }

    public void requireAccessTo(UUID resourceShopId) {
        if (resourceShopId == null || !requireActiveShopId().equals(resourceShopId)) {
            throw new AccessDeniedException("You are not allowed to access this shop's data");
        }
    }
}
