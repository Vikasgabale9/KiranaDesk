package com.kirana.common.security;

import com.kirana.identity.domain.UserStatus;
import com.kirana.identity.infrastructure.UserAccountRepository;
import com.kirana.shop.domain.MembershipStatus;
import com.kirana.shop.domain.ShopStatus;
import com.kirana.shop.infrastructure.ShopMembershipRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Set;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private static final Logger log=LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX="Bearer ";
    private final JwtTokenService tokenService;
    private final ShopMembershipRepository memberships;
    private final UserAccountRepository users;
    private final SecurityErrorResponseWriter responseWriter;
    public JwtAuthenticationFilter(JwtTokenService tokenService, ShopMembershipRepository memberships,
            UserAccountRepository users, SecurityErrorResponseWriter responseWriter) {
        this.tokenService=tokenService; this.memberships=memberships; this.users=users; this.responseWriter=responseWriter;
    }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException {
        String authorization=request.getHeader(HttpHeaders.AUTHORIZATION);
        if(authorization!=null&&authorization.regionMatches(true,0,BEARER_PREFIX,0,BEARER_PREFIX.length())) {
            try {
                KiranaPrincipal tokenPrincipal=tokenService.parseAccessToken(authorization.substring(BEARER_PREFIX.length()).trim());
                var user=users.findById(tokenPrincipal.userId()).filter(u->u.getStatus()==UserStatus.ACTIVE).orElseThrow();
                if(tokenPrincipal.tokenVersion()!=user.getTokenVersion()) throw new IllegalStateException("Token has been revoked");
                KiranaPrincipal principal;
                if(tokenPrincipal.activeShopId()!=null) {
                    var membership=memberships.findByShop_IdAndUser_IdAndStatus(tokenPrincipal.activeShopId(),tokenPrincipal.userId(),MembershipStatus.ACTIVE).orElseThrow();
                    if(membership.getShop().getStatus()!=ShopStatus.ACTIVE) throw new IllegalStateException("Shop is inactive");
                    principal=new KiranaPrincipal(user.getId(),tokenPrincipal.activeShopId(),Set.of(membership.getRole().name()),user.isMustChangePassword(),user.getTokenVersion());
                } else {
                    principal=new KiranaPrincipal(user.getId(),null,Set.of(),user.isMustChangePassword(),user.getTokenVersion());
                }
                if(principal.mustChangePassword()&&!request.getRequestURI().equals("/api/v1/me/change-password")) {
                    responseWriter.write(request,response,HttpStatus.FORBIDDEN,"PASSWORD_CHANGE_REQUIRED","Update your password before using the application.");
                    return;
                }
                var authorities=principal.roles().stream().map(role->new SimpleGrantedAuthority("ROLE_"+role)).toList();
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,null,authorities));
            } catch(JwtException|IllegalArgumentException|java.util.NoSuchElementException|IllegalStateException exception) {
                SecurityContextHolder.clearContext();
                log.debug("Rejected invalid or inactive bearer token for request path {}",request.getRequestURI());
            }
        }
        chain.doFilter(request,response);
    }
}
