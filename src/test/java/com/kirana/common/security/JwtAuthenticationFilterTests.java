package com.kirana.common.security;

import com.kirana.identity.domain.UserAccount;
import com.kirana.identity.domain.UserStatus;
import com.kirana.identity.infrastructure.UserAccountRepository;
import com.kirana.shop.domain.*;
import com.kirana.shop.infrastructure.ShopMembershipRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTests {
    private static final String SECRET="local-test-secret-that-is-at-least-32-bytes-long-123456";
    @AfterEach void clearSecurityContext(){SecurityContextHolder.clearContext();}

    @Test void validBearerTokenLoadsCurrentMembershipRoleFromDatabase() throws Exception {
        JwtTokenService tokenService=new JwtTokenService(new JwtProperties(SECRET,"kirana-test",900),Clock.systemUTC());
        UUID userId=UUID.randomUUID(), shopId=UUID.randomUUID();
        UserAccount user=mock(UserAccount.class); when(user.getId()).thenReturn(userId); when(user.getStatus()).thenReturn(UserStatus.ACTIVE); when(user.isMustChangePassword()).thenReturn(false); when(user.getTokenVersion()).thenReturn(0);
        Shop shop=mock(Shop.class); when(shop.getStatus()).thenReturn(ShopStatus.ACTIVE);
        ShopMembership membership=mock(ShopMembership.class); when(membership.getUser()).thenReturn(user); when(membership.getShop()).thenReturn(shop); when(membership.getRole()).thenReturn(ShopRole.MANAGER);
        UserAccountRepository users=mock(UserAccountRepository.class); when(users.findById(userId)).thenReturn(Optional.of(user));
        ShopMembershipRepository memberships=mock(ShopMembershipRepository.class); when(memberships.findByShop_IdAndUser_IdAndStatus(shopId,userId,MembershipStatus.ACTIVE)).thenReturn(Optional.of(membership));
        JwtAuthenticationFilter filter=new JwtAuthenticationFilter(tokenService,memberships,users,new SecurityErrorResponseWriter());
        MockHttpServletRequest request=new MockHttpServletRequest(); request.addHeader("Authorization","Bearer "+tokenService.issueAccessToken(userId,shopId,Set.of("OWNER")));
        filter.doFilter(request,new MockHttpServletResponse(),new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities()).extracting("authority").containsExactly("ROLE_MANAGER");
    }

    @Test void inactiveMembershipCannotAuthenticateSelectedShopToken() throws Exception {
        JwtTokenService tokenService=new JwtTokenService(new JwtProperties(SECRET,"kirana-test",900),Clock.systemUTC());
        UUID userId=UUID.randomUUID(), shopId=UUID.randomUUID();
        UserAccount user=mock(UserAccount.class); when(user.getId()).thenReturn(userId); when(user.getStatus()).thenReturn(UserStatus.ACTIVE); when(user.getTokenVersion()).thenReturn(0);
        UserAccountRepository users=mock(UserAccountRepository.class); when(users.findById(userId)).thenReturn(Optional.of(user));
        ShopMembershipRepository memberships=mock(ShopMembershipRepository.class); when(memberships.findByShop_IdAndUser_IdAndStatus(shopId,userId,MembershipStatus.ACTIVE)).thenReturn(Optional.empty());
        JwtAuthenticationFilter filter=new JwtAuthenticationFilter(tokenService,memberships,users,new SecurityErrorResponseWriter());
        MockHttpServletRequest request=new MockHttpServletRequest(); request.addHeader("Authorization","Bearer "+tokenService.issueAccessToken(userId,shopId,Set.of("OWNER")));
        filter.doFilter(request,new MockHttpServletResponse(),new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test void temporaryPasswordMustBeChangedBeforeOtherRequests() throws Exception {
        JwtTokenService tokenService=new JwtTokenService(new JwtProperties(SECRET,"kirana-test",900),Clock.systemUTC());
        UUID userId=UUID.randomUUID();
        UserAccount user=mock(UserAccount.class); when(user.getId()).thenReturn(userId); when(user.getStatus()).thenReturn(UserStatus.ACTIVE); when(user.isMustChangePassword()).thenReturn(true); when(user.getTokenVersion()).thenReturn(0);
        UserAccountRepository users=mock(UserAccountRepository.class); when(users.findById(userId)).thenReturn(Optional.of(user));
        JwtAuthenticationFilter filter=new JwtAuthenticationFilter(tokenService,mock(ShopMembershipRepository.class),users,new SecurityErrorResponseWriter());
        MockHttpServletRequest request=new MockHttpServletRequest("GET","/api/v1/me/profile"); request.addHeader("Authorization","Bearer "+tokenService.issueAccessToken(userId,null,Set.of()));
        MockHttpServletResponse response=new MockHttpServletResponse();
        filter.doFilter(request,response,new MockFilterChain());
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("PASSWORD_CHANGE_REQUIRED");
    }

    @Test void invalidBearerTokenDoesNotAuthenticateRequest() throws Exception {
        JwtTokenService tokenService=new JwtTokenService(new JwtProperties(SECRET,"kirana-test",900),Clock.systemUTC());
        JwtAuthenticationFilter filter=new JwtAuthenticationFilter(tokenService,mock(ShopMembershipRepository.class),mock(UserAccountRepository.class),new SecurityErrorResponseWriter());
        MockHttpServletRequest request=new MockHttpServletRequest(); request.addHeader("Authorization","Bearer invalid-token");
        filter.doFilter(request,new MockHttpServletResponse(),new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
