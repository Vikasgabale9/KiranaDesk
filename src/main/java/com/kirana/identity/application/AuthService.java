package com.kirana.identity.application;

import com.kirana.audit.application.AuditService;
import com.kirana.common.exception.ApplicationException;
import com.kirana.identity.api.IdentityRequests;
import com.kirana.identity.api.IdentityResponses;
import com.kirana.identity.domain.UserAccount;
import com.kirana.identity.domain.UserStatus;
import com.kirana.identity.infrastructure.UserAccountRepository;
import com.kirana.shop.domain.*;
import com.kirana.shop.infrastructure.ShopMembershipRepository;
import com.kirana.shop.infrastructure.ShopRepository;
import com.kirana.common.security.JwtProperties;
import com.kirana.common.security.JwtTokenService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {
    private final UserAccountRepository users;
    private final ShopRepository shops;
    private final ShopMembershipRepository memberships;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokenService;
    private final JwtProperties jwtProperties;
    private final RefreshTokenService refreshTokens;
    private final IdentityMapper mapper;
    private final AuditService audit;
    private final Clock clock;

    public AuthService(UserAccountRepository users, ShopRepository shops, ShopMembershipRepository memberships,
            PasswordEncoder passwordEncoder, JwtTokenService tokenService, JwtProperties jwtProperties,
            RefreshTokenService refreshTokens, IdentityMapper mapper, AuditService audit, Clock clock) {
        this.users=users; this.shops=shops; this.memberships=memberships; this.passwordEncoder=passwordEncoder;
        this.tokenService=tokenService; this.jwtProperties=jwtProperties; this.refreshTokens=refreshTokens;
        this.mapper=mapper; this.audit=audit; this.clock=clock;
    }

    @Transactional
    public IdentityResponses.AuthView register(IdentityRequests.RegisterRequest request) {
        validatePasswordBytes(request.password());
        String email=UserAccount.normalizeEmail(request.email());
        String phone=UserAccount.normalizePhone(request.phone());
        ensureIdentifiersAvailable(email, phone);
        UserAccount user=users.save(new UserAccount(request.fullName(), email, phone, passwordEncoder.encode(request.password()), false));
        Shop shop=shops.save(new Shop(request.shopName(), request.shopPhone(), request.shopAddress(), null, "INR", "Asia/Kolkata", 4));
        ShopMembership membership=memberships.save(new ShopMembership(shop, user, ShopRole.OWNER, user));
        user.recordLogin(clock.instant());
        audit.record(shop.getId(), user.getId(), "OWNER_REGISTERED", "USER", user.getId(), "Owner account and initial shop created");
        return authView(user, membership, List.of(membership));
    }

    @Transactional
    public IdentityResponses.AuthView login(IdentityRequests.LoginRequest request) {
        String identifier=request.identifier().trim();
        if (!identifier.contains("@")) identifier=UserAccount.normalizePhone(identifier);
        UserAccount user=users.findByLoginIdentifier(identifier)
                .filter(account -> account.getStatus()==UserStatus.ACTIVE)
                .orElseThrow(this::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) throw invalidCredentials();
        List<ShopMembership> allActiveMemberships=memberships.findAllByUser_IdAndStatusOrderByJoinedAtAsc(user.getId(), MembershipStatus.ACTIVE);
        if (allActiveMemberships.isEmpty()) throw new ApplicationException("NO_ACTIVE_SHOP", "This account is not linked to an active shop.", HttpStatus.FORBIDDEN);
        List<ShopMembership> active=allActiveMemberships.stream().filter(m -> m.getShop().getStatus()==ShopStatus.ACTIVE).toList();
        user.recordLogin(clock.instant());
        ShopMembership selected=active.size()==1?active.getFirst():null;
        audit.record(selected==null?null:selected.getShop().getId(), user.getId(), "USER_LOGIN", "USER", user.getId(), "Successful login");
        return authView(user, selected, active);
    }

    @Transactional
    public IdentityResponses.AuthView switchShop(UUID userId, UUID shopId) {
        UserAccount user=users.findById(userId).filter(u -> u.getStatus()==UserStatus.ACTIVE)
                .orElseThrow(this::invalidCredentials);
        ShopMembership membership=memberships.findByShop_IdAndUser_IdAndStatus(shopId, userId, MembershipStatus.ACTIVE)
                .filter(m -> m.getShop().getStatus()==ShopStatus.ACTIVE)
                .orElseThrow(() -> new ApplicationException("SHOP_ACCESS_DENIED", "You do not have access to this active shop.", HttpStatus.FORBIDDEN));
        List<ShopMembership> active=memberships.findAllByUser_IdAndStatusOrderByJoinedAtAsc(userId, MembershipStatus.ACTIVE)
                .stream().filter(m -> m.getShop().getStatus()==ShopStatus.ACTIVE).toList();
        audit.record(shopId,userId,"SHOP_SWITCHED","SHOP",shopId,"Active shop context changed");
        return authView(user, membership, active);
    }

    @Transactional(noRollbackFor = ApplicationException.class)
    public IdentityResponses.AuthView refresh(IdentityRequests.RefreshTokenRequest request) {
        RefreshTokenService.RotatedRefreshToken rotated = refreshTokens.rotate(request.refreshToken());
        UserAccount user = rotated.user();
        List<ShopMembership> active = memberships.findAllByUser_IdAndStatusOrderByJoinedAtAsc(user.getId(), MembershipStatus.ACTIVE)
                .stream().filter(m -> m.getShop().getStatus() == ShopStatus.ACTIVE).toList();
        if (active.isEmpty()) {
            throw new ApplicationException("NO_ACTIVE_SHOP", "This account is not linked to an active shop.", HttpStatus.FORBIDDEN);
        }
        ShopMembership selected = null;
        if (rotated.shopId() != null) {
            selected = active.stream()
                    .filter(m -> m.getShop().getId().equals(rotated.shopId()))
                    .findFirst()
                    .orElse(null);
        }
        if (selected == null && active.size() == 1) {
            selected = active.getFirst();
        }
        return buildAuthView(user, selected, active, rotated.refreshToken());
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokens.revoke(refreshToken);
    }

    private IdentityResponses.AuthView authView(UserAccount user, ShopMembership active, List<ShopMembership> memberships) {
        String refreshToken = refreshTokens.issue(user, active == null ? null : active.getShop());
        return buildAuthView(user, active, memberships, refreshToken);
    }

    private IdentityResponses.AuthView buildAuthView(UserAccount user, ShopMembership active, List<ShopMembership> memberships, String refreshToken) {
        UUID shopId=active==null?null:active.getShop().getId();
        List<String> roles=active==null?List.of():List.of(active.getRole().name());
        String token=tokenService.issueAccessToken(user.getId(), shopId, roles, user.getTokenVersion());
        return new IdentityResponses.AuthView(token, refreshToken, "Bearer", jwtProperties.accessTokenTtlSeconds(),
                jwtProperties.refreshTokenTtlSeconds(), mapper.user(user),
                active==null?null:mapper.shop(active), memberships.stream().map(mapper::shop).toList());
    }

    private void ensureIdentifiersAvailable(String email, String phone) {
        if (email!=null && users.existsByEmailIgnoreCase(email)) throw new ApplicationException("EMAIL_ALREADY_REGISTERED", "This email address is already registered.", HttpStatus.CONFLICT);
        if (phone!=null && users.existsByPhone(phone)) throw new ApplicationException("PHONE_ALREADY_REGISTERED", "This phone number is already registered.", HttpStatus.CONFLICT);
    }
    private ApplicationException invalidCredentials() { return new ApplicationException("INVALID_CREDENTIALS", "The supplied login details are incorrect.", HttpStatus.UNAUTHORIZED); }
    public static void validatePasswordBytes(String password) {
        if (password == null || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72
                || password.codePoints().noneMatch(Character::isUpperCase)
                || password.codePoints().noneMatch(Character::isDigit)
                || password.codePoints().noneMatch(cp -> !Character.isLetterOrDigit(cp))) {
            throw new ApplicationException("PASSWORD_POLICY_VIOLATION",
                    "Password does not meet the required password policy.", HttpStatus.BAD_REQUEST);
        }
    }
}
