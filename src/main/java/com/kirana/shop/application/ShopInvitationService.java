package com.kirana.shop.application;

import com.kirana.audit.application.AuditService;
import com.kirana.common.exception.ApplicationException;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.identity.api.IdentityResponses;
import com.kirana.identity.application.AuthService;
import com.kirana.identity.application.IdentityMapper;
import com.kirana.identity.application.RefreshTokenService;
import com.kirana.identity.domain.UserAccount;
import com.kirana.identity.infrastructure.UserAccountRepository;
import com.kirana.shop.api.ShopRequests;
import com.kirana.shop.api.ShopResponses;
import com.kirana.shop.domain.*;
import com.kirana.shop.infrastructure.ShopInvitationRepository;
import com.kirana.shop.infrastructure.ShopMembershipRepository;
import com.kirana.common.security.JwtProperties;
import com.kirana.common.security.JwtTokenService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class ShopInvitationService {
    private static final Duration INVITATION_TTL=Duration.ofHours(48);
    private static final SecureRandom RANDOM=new SecureRandom();
    private final ShopInvitationRepository invitations; private final ShopMembershipRepository memberships;
    private final UserAccountRepository users; private final PasswordEncoder encoder;
    private final JwtTokenService tokens; private final JwtProperties jwtProperties; private final RefreshTokenService refreshTokens; private final IdentityMapper identityMapper;
    private final AuditService audit; private final Clock clock;

    public ShopInvitationService(ShopInvitationRepository invitations,ShopMembershipRepository memberships,
            UserAccountRepository users,PasswordEncoder encoder,JwtTokenService tokens,JwtProperties jwtProperties,
            RefreshTokenService refreshTokens,IdentityMapper identityMapper,AuditService audit,Clock clock){
        this.invitations=invitations;this.memberships=memberships;this.users=users;this.encoder=encoder;
        this.tokens=tokens;this.jwtProperties=jwtProperties;this.refreshTokens=refreshTokens;this.identityMapper=identityMapper;this.audit=audit;this.clock=clock;
    }

    @Transactional
    public ShopResponses.InvitationCreatedView create(UUID actorId,UUID shopId,ShopRequests.CreateInvitationRequest request){
        ShopMembership actor=requireActor(actorId,shopId);
        if(actor.getRole()!=ShopRole.OWNER&&actor.getRole()!=ShopRole.MANAGER)throw new AccessDeniedException("Only owners and managers can invite employees");
        if(request.role()==ShopRole.OWNER)throw new ApplicationException("OWNER_INVITATION_NOT_ALLOWED","Owner invitations are not supported.",HttpStatus.BAD_REQUEST);
        if(actor.getRole()==ShopRole.MANAGER&&request.role()!=ShopRole.STAFF)throw new AccessDeniedException("Managers can invite staff members only");
        String email=UserAccount.normalizeEmail(request.email());String phone=UserAccount.normalizePhone(request.phone());
        if(email!=null&&users.findByLoginIdentifier(email).isPresent())throw new ApplicationException("ACCOUNT_ALREADY_EXISTS","This email is already registered. Add the existing account to the shop instead.",HttpStatus.CONFLICT);
        if(phone!=null&&users.findByLoginIdentifier(phone).isPresent())throw new ApplicationException("ACCOUNT_ALREADY_EXISTS","This phone is already registered. Add the existing account to the shop instead.",HttpStatus.CONFLICT);
        Instant now=clock.instant();
        boolean duplicate=false;
        boolean expiredRowsChanged=false;
        for(ShopInvitation existing:invitations.findAllByShop_IdAndStatus(shopId,InvitationStatus.PENDING)){
            if(!existing.getExpiresAt().isAfter(now)){existing.expire();expiredRowsChanged=true;continue;}
            if((email!=null&&email.equalsIgnoreCase(existing.getEmail()))||(phone!=null&&phone.equals(existing.getPhone())))duplicate=true;
        }
        if(expiredRowsChanged)invitations.flush();
        if(duplicate)throw new ApplicationException("INVITATION_ALREADY_PENDING","A pending invitation already exists for this email or phone.",HttpStatus.CONFLICT);
        String rawToken=createRawToken();String hash=hashToken(rawToken);
        ShopInvitation invitation=invitations.save(new ShopInvitation(actor.getShop(),actor.getUser(),email,phone,request.role(),hash,now.plus(INVITATION_TTL)));
        audit.record(shopId,actorId,"EMPLOYEE_INVITED","SHOP_INVITATION",invitation.getId(),"Invitation created for role "+request.role());
        return new ShopResponses.InvitationCreatedView(invitation.getId(),rawToken,email,phone,request.role().name(),invitation.getStatus().name(),invitation.getExpiresAt());
    }

    @Transactional(readOnly=true)
    public List<ShopResponses.InvitationView> list(UUID actorId,UUID shopId){
        ShopMembership actor=requireActor(actorId,shopId);
        if(actor.getRole()==ShopRole.STAFF)throw new AccessDeniedException("Only owners and managers can view invitations");
        return invitations.findAllByShop_IdOrderByCreatedAtDesc(shopId).stream().map(i->{
            String status=i.getStatus()==InvitationStatus.PENDING&&!i.getExpiresAt().isAfter(clock.instant())?InvitationStatus.EXPIRED.name():i.getStatus().name();
            return new ShopResponses.InvitationView(i.getId(),i.getEmail(),i.getPhone(),i.getRole().name(),status,i.getExpiresAt(),i.getCreatedAt());
        }).toList();
    }

    @Transactional
    public void revoke(UUID actorId,UUID shopId,UUID invitationId){
        ShopMembership actor=requireActor(actorId,shopId);
        if(actor.getRole()!=ShopRole.OWNER&&actor.getRole()!=ShopRole.MANAGER)throw new AccessDeniedException("Only owners and managers can revoke invitations");
        ShopInvitation invitation=invitations.findByIdAndShop_Id(invitationId,shopId).orElseThrow(()->new ApplicationException("INVITATION_NOT_FOUND","Invitation was not found.",HttpStatus.NOT_FOUND));
        if(actor.getRole()==ShopRole.MANAGER&&invitation.getRole()!=ShopRole.STAFF)throw new AccessDeniedException("Managers can revoke staff invitations only");
        if(invitation.getStatus()!=InvitationStatus.PENDING)throw new ApplicationException("INVITATION_NOT_PENDING","This invitation is no longer pending.",HttpStatus.CONFLICT);
        if(!invitation.getExpiresAt().isAfter(clock.instant()))throw new ApplicationException("INVITATION_EXPIRED","This invitation has expired.",HttpStatus.GONE);
        invitation.revoke();audit.record(shopId,actorId,"EMPLOYEE_INVITATION_REVOKED","SHOP_INVITATION",invitationId,"Invitation revoked");
    }

    @Transactional
    public IdentityResponses.AuthView accept(ShopRequests.AcceptInvitationRequest request){
        String hash=hashToken(request.token());
        ShopInvitation invitation=invitations.findByTokenHash(hash).orElseThrow(()->new ApplicationException("INVITATION_INVALID","Invitation token is invalid.",HttpStatus.UNAUTHORIZED));
        if(invitation.getStatus()!=InvitationStatus.PENDING)throw new ApplicationException("INVITATION_NOT_PENDING","This invitation is no longer available.",HttpStatus.CONFLICT);
        if(!invitation.getExpiresAt().isAfter(clock.instant()))throw new ApplicationException("INVITATION_EXPIRED","This invitation has expired.",HttpStatus.GONE);
        if(invitation.getShop().getStatus()!=ShopStatus.ACTIVE)throw new ApplicationException("SHOP_INACTIVE","The invited shop is inactive.",HttpStatus.CONFLICT);
        if(invitation.getEmail()!=null&&users.existsByEmailIgnoreCase(invitation.getEmail()))throw new ApplicationException("ACCOUNT_ALREADY_EXISTS","An account already uses this email. Ask the shop owner to add the existing account.",HttpStatus.CONFLICT);
        if(invitation.getPhone()!=null&&users.existsByPhone(invitation.getPhone()))throw new ApplicationException("ACCOUNT_ALREADY_EXISTS","An account already uses this phone. Ask the shop owner to add the existing account.",HttpStatus.CONFLICT);
        AuthService.validatePasswordBytes(request.password());
        UserAccount user=users.save(new UserAccount(request.fullName(),invitation.getEmail(),invitation.getPhone(),encoder.encode(request.password()),false));
        user.recordLogin(clock.instant());
        ShopMembership membership=memberships.save(new ShopMembership(invitation.getShop(),user,invitation.getRole(),invitation.getInvitedBy()));
        invitation.accept(user);
        audit.record(invitation.getShop().getId(),user.getId(),"EMPLOYEE_INVITATION_ACCEPTED","SHOP_MEMBERSHIP",membership.getId(),"Invitation accepted");
        String token=tokens.issueAccessToken(user.getId(),invitation.getShop().getId(),List.of(invitation.getRole().name()),user.getTokenVersion());
        String refreshToken=refreshTokens.issue(user,invitation.getShop());
        IdentityResponses.UserView userView=identityMapper.user(user);
        IdentityResponses.ShopView shopView=identityMapper.shop(membership);
        return new IdentityResponses.AuthView(token,refreshToken,"Bearer",jwtProperties.accessTokenTtlSeconds(),jwtProperties.refreshTokenTtlSeconds(),userView,shopView,List.of(shopView));
    }

    private ShopMembership requireActor(UUID actorId,UUID shopId){
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        if(authentication==null||!(authentication.getPrincipal() instanceof KiranaPrincipal principal)||!actorId.equals(principal.userId())||!shopId.equals(principal.activeShopId()))
            throw new AccessDeniedException("Select this shop before managing its invitations");
        return memberships.findByShop_IdAndUser_IdAndStatus(shopId,actorId,MembershipStatus.ACTIVE)
                .filter(m->m.getShop().getStatus()==ShopStatus.ACTIVE).orElseThrow(()->new AccessDeniedException("You do not have active access to this shop"));
    }
    private String createRawToken(){byte[] bytes=new byte[32];RANDOM.nextBytes(bytes);return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
    private String hashToken(String token){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));}
        catch(Exception exception){throw new IllegalStateException("SHA-256 is unavailable",exception);}
    }
}
