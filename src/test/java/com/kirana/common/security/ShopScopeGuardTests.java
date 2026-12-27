package com.kirana.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShopScopeGuardTests {

    private final ShopScopeGuard guard = new ShopScopeGuard();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requiresAuthenticatedActiveShop() {
        assertThatThrownBy(guard::requireActiveShopId)
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void returnsActiveShopForAuthenticatedPrincipal() {
        UUID shopId = UUID.randomUUID();
        authenticate(new KiranaPrincipal(UUID.randomUUID(), shopId, Set.of("OWNER")));

        assertThat(guard.requireActiveShopId()).isEqualTo(shopId);
    }

    @Test
    void rejectsAccessToDifferentShop() {
        authenticate(new KiranaPrincipal(UUID.randomUUID(), UUID.randomUUID(), Set.of("OWNER")));

        assertThatThrownBy(() -> guard.requireAccessTo(UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
    }

    private void authenticate(KiranaPrincipal principal) {
        var authentication = new UsernamePasswordAuthenticationToken(
                principal, null, AuthorityUtils.createAuthorityList("ROLE_OWNER")
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
