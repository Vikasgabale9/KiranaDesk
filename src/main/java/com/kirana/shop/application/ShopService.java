package com.kirana.shop.application;

import com.kirana.audit.application.AuditService;
import com.kirana.common.exception.ApplicationException;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.identity.domain.UserAccount;
import com.kirana.identity.domain.UserStatus;
import com.kirana.identity.infrastructure.UserAccountRepository;
import com.kirana.shop.api.ShopRequests;
import com.kirana.shop.api.ShopResponses;
import com.kirana.shop.domain.*;
import com.kirana.shop.infrastructure.ShopMembershipRepository;
import com.kirana.shop.infrastructure.ShopRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;

@Service
public class ShopService {
    private final ShopRepository shops;
    private final ShopMembershipRepository memberships;
    private final UserAccountRepository users;
    private final AuditService audit;
    public ShopService(ShopRepository shops, ShopMembershipRepository memberships, UserAccountRepository users,
            AuditService audit) {
        this.shops=shops; this.memberships=memberships; this.users=users; this.audit=audit;
    }

    @Transactional(readOnly=true)
    public List<ShopResponses.ShopView> listShops(UUID userId) {
        return memberships.findAllByUser_IdAndStatusOrderByJoinedAtAsc(userId,MembershipStatus.ACTIVE).stream()
                .filter(m -> m.getShop().getStatus()==ShopStatus.ACTIVE).map(m -> view(m.getShop(),m.getRole().name())).toList();
    }
    @Transactional
    public ShopResponses.ShopView createShop(UUID actorId, ShopRequests.CreateShopRequest request) {
        UserAccount actor=requireActiveUser(actorId);
        KiranaPrincipal principal=currentPrincipal();
        if (!principal.roles().contains(ShopRole.OWNER.name())) throw new AccessDeniedException("Only an owner can create another shop");
        Shop shop=shops.save(new Shop(request.name(),request.phone(),request.address(),request.gstin(),
                defaultValue(request.currency(),"INR"),request.timezone(),request.financialYearStartMonth()));
        memberships.save(new ShopMembership(shop,actor,ShopRole.OWNER,actor));
        audit.record(shop.getId(),actorId,"SHOP_CREATED","SHOP",shop.getId(),"Shop created");
        return view(shop,ShopRole.OWNER.name());
    }

    @Transactional(readOnly=true)
    public List<ShopResponses.ShopView> listInactiveOwnedShops(UUID userId) {
        return memberships.findAllByUser_IdAndStatusOrderByJoinedAtAsc(userId,MembershipStatus.ACTIVE).stream()
                .filter(m -> m.getRole()==ShopRole.OWNER && m.getShop().getStatus()==ShopStatus.INACTIVE)
                .map(m -> view(m.getShop(),m.getRole().name())).toList();
    }
    @Transactional
    public ShopResponses.ShopView reactivateShop(UUID actorId, UUID shopId) {
        UserAccount actor=requireActiveUser(actorId);
        Shop shop=shops.findById(shopId).orElseThrow(()->new ApplicationException("SHOP_NOT_FOUND","Shop was not found.",HttpStatus.NOT_FOUND));
        ShopMembership membership=memberships.findByShop_IdAndUser_IdAndStatus(shopId,actorId,MembershipStatus.ACTIVE)
                .orElseThrow(()->new AccessDeniedException("You do not have active membership in this shop"));
        if(membership.getRole()!=ShopRole.OWNER) throw new AccessDeniedException("Only the shop owner can reactivate a shop");
        if(shop.getStatus()==ShopStatus.ACTIVE) throw new ApplicationException("SHOP_ALREADY_ACTIVE","This shop is already active.",HttpStatus.CONFLICT);
        shop.activate();
        audit.record(shopId,actorId,"SHOP_REACTIVATED","SHOP",shopId,"Shop reactivated");
        return view(shop,ShopRole.OWNER.name());
    }

    @Transactional(readOnly=true)
    public ShopResponses.ShopView getShop(UUID actorId, UUID shopId) { ShopMembership membership=requireActiveMembership(actorId,shopId); return view(requireActiveShop(shopId),membership.getRole().name()); }
    @Transactional
    public ShopResponses.ShopView updateShop(UUID actorId, UUID shopId, ShopRequests.UpdateShopRequest request) {
        ShopMembership membership=requireActiveMembership(actorId,shopId); Shop shop=requireActiveShop(shopId);
        if(membership.getRole()!=ShopRole.OWNER && membership.getRole()!=ShopRole.MANAGER) throw new AccessDeniedException("Only owners and managers can update shop details");
        shop.updateDetails(request.name(),request.phone(),request.address(),request.gstin(),defaultValue(request.currency(),"INR"),request.timezone(),request.financialYearStartMonth());
        audit.record(shopId,actorId,"SHOP_UPDATED","SHOP",shopId,"Shop profile updated");
        return view(shop,membership.getRole().name());
    }
    @Transactional
    public void deactivateShop(UUID actorId, UUID shopId) {
        ShopMembership actor=requireActiveMembership(actorId,shopId); Shop shop=requireActiveShop(shopId);
        if(actor.getRole()!=ShopRole.OWNER) throw new AccessDeniedException("Only the shop owner can deactivate a shop");
        shop.deactivate(); audit.record(shopId,actorId,"SHOP_DEACTIVATED","SHOP",shopId,"Shop deactivated");
    }
    @Transactional(readOnly=true)
    public List<ShopResponses.MemberView> listMembers(UUID actorId, UUID shopId) {
        requireActiveMembership(actorId,shopId);
        return memberships.findAllByShop_IdOrderByJoinedAtAsc(shopId).stream().map(this::memberView).toList();
    }
    @Transactional
    public ShopResponses.MemberView addMember(UUID actorId, UUID shopId, ShopRequests.AddMemberRequest request) {
        ShopMembership actor=requireActiveMembership(actorId,shopId); Shop shop=requireActiveShop(shopId);
        if(actor.getRole()!=ShopRole.OWNER && actor.getRole()!=ShopRole.MANAGER) throw new AccessDeniedException("Only owners and managers can add employees");
        if(request.role()==ShopRole.OWNER) throw new ApplicationException("OWNER_ASSIGNMENT_NOT_ALLOWED","An additional owner cannot be assigned through employee creation.",HttpStatus.BAD_REQUEST);
        if(actor.getRole()==ShopRole.MANAGER && request.role()!=ShopRole.STAFF) throw new AccessDeniedException("Managers can add staff members only");
        String email=UserAccount.normalizeEmail(request.email()); String phone=UserAccount.normalizePhone(request.phone());
        UserAccount byEmail=email==null?null:users.findByLoginIdentifier(email).orElse(null);
        UserAccount byPhone=phone==null?null:users.findByLoginIdentifier(phone).orElse(null);
        if(byEmail!=null&&byPhone!=null&&!byEmail.getId().equals(byPhone.getId())) throw new ApplicationException("IDENTIFIER_CONFLICT","The supplied email and phone belong to different accounts.",HttpStatus.CONFLICT);
        UserAccount user=byEmail!=null?byEmail:byPhone;
        if(user==null) throw new ApplicationException("INVITATION_REQUIRED","This person does not have an account. Create an employee invitation instead.",HttpStatus.NOT_FOUND);
        if(user.getStatus()!=UserStatus.ACTIVE) throw new ApplicationException("USER_DISABLED","This user account is disabled.",HttpStatus.CONFLICT);
        if(email!=null&&!email.equals(user.getEmail())) throw new ApplicationException("IDENTIFIER_CONFLICT","The supplied email does not match the existing account.",HttpStatus.CONFLICT);
        if(phone!=null&&!phone.equals(user.getPhone())) throw new ApplicationException("IDENTIFIER_CONFLICT","The supplied phone does not match the existing account.",HttpStatus.CONFLICT);
        if(memberships.findByShop_IdAndUser_Id(shopId,user.getId()).isPresent()) throw new ApplicationException("MEMBERSHIP_EXISTS","This user already has a membership for this shop. Reactivate the existing membership if appropriate.",HttpStatus.CONFLICT);
        ShopMembership membership=memberships.save(new ShopMembership(shop,user,request.role(),users.getReferenceById(actorId)));
        audit.record(shopId,actorId,"MEMBER_ADDED","SHOP_MEMBERSHIP",membership.getId(),"Member added with role "+request.role());
        return memberView(membership);
    }
    @Transactional
    public ShopResponses.MemberView changeMemberRole(UUID actorId, UUID shopId, UUID membershipId, ShopRole newRole) {
        ShopMembership actor=requireActiveMembership(actorId,shopId);
        if(actor.getRole()!=ShopRole.OWNER) throw new AccessDeniedException("Only the shop owner can change employee roles");
        if(newRole==ShopRole.OWNER) throw new ApplicationException("OWNER_ASSIGNMENT_NOT_ALLOWED","Owner transfer is not supported in this release.",HttpStatus.BAD_REQUEST);
        ShopMembership target=requireMembership(membershipId,shopId);
        if(target.getRole()==ShopRole.OWNER) throw new ApplicationException("OWNER_ROLE_PROTECTED","The owner role cannot be changed through employee management.",HttpStatus.CONFLICT);
        target.changeRole(newRole);
        audit.record(shopId,actorId,"MEMBER_ROLE_CHANGED","SHOP_MEMBERSHIP",membershipId,"Role changed to "+newRole);
        return memberView(target);
    }
    @Transactional
    public ShopResponses.MemberView changeMemberStatus(UUID actorId, UUID shopId, UUID membershipId, MembershipStatus status) {
        ShopMembership actor=requireActiveMembership(actorId,shopId);
        if(actor.getRole()!=ShopRole.OWNER && actor.getRole()!=ShopRole.MANAGER) throw new AccessDeniedException("Only owners and managers can change employee status");
        ShopMembership target=requireMembership(membershipId,shopId);
        if(target.getRole()==ShopRole.OWNER) throw new ApplicationException("OWNER_ROLE_PROTECTED","The owner membership cannot be disabled.",HttpStatus.CONFLICT);
        if(actor.getRole()==ShopRole.MANAGER && target.getRole()!=ShopRole.STAFF) throw new AccessDeniedException("Managers can manage staff members only");
        if(status==MembershipStatus.DISABLED) target.disable();
        else {
            if(target.getUser().getStatus()!=UserStatus.ACTIVE) throw new ApplicationException("USER_DISABLED","A disabled user account cannot be reactivated through shop membership management.",HttpStatus.CONFLICT);
            target.activate();
        }
        audit.record(shopId,actorId,"MEMBER_STATUS_CHANGED","SHOP_MEMBERSHIP",membershipId,"Membership status changed to "+status);
        return memberView(target);
    }
    @Transactional(readOnly=true)
    public Page<ShopResponses.AuditView> auditHistory(UUID actorId, UUID shopId, Pageable pageable) {
        ShopMembership actor=requireActiveMembership(actorId,shopId);
        if(actor.getRole()==ShopRole.STAFF) throw new AccessDeniedException("Only owners and managers can view audit history");
        return audit.history(shopId,pageable).map(e -> new ShopResponses.AuditView(e.getId(),e.getShopId(),e.getActorUserId(),e.getAction(),e.getEntityType(),e.getEntityId(),e.getDetails(),e.getCreatedAt()));
    }
    private Shop requireActiveShop(UUID id) { return shops.findByIdAndStatus(id,ShopStatus.ACTIVE).orElseThrow(() -> new ApplicationException("SHOP_NOT_FOUND","Active shop was not found.",HttpStatus.NOT_FOUND)); }
    private UserAccount requireActiveUser(UUID id) { return users.findById(id).filter(u->u.getStatus()==UserStatus.ACTIVE).orElseThrow(()->new ApplicationException("USER_NOT_FOUND","Active user was not found.",HttpStatus.NOT_FOUND)); }
    private ShopMembership requireActiveMembership(UUID userId, UUID shopId) {
        KiranaPrincipal principal=currentPrincipal();
        if (!userId.equals(principal.userId()) || principal.activeShopId()==null || !shopId.equals(principal.activeShopId()))
            throw new AccessDeniedException("Select this shop before accessing its information");
        return memberships.findByShop_IdAndUser_IdAndStatus(shopId,userId,MembershipStatus.ACTIVE)
                .filter(m->m.getShop().getStatus()==ShopStatus.ACTIVE)
                .orElseThrow(()->new AccessDeniedException("You do not have active access to this shop"));
    }
    private KiranaPrincipal currentPrincipal() {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        if(authentication==null || !(authentication.getPrincipal() instanceof KiranaPrincipal principal))
            throw new AccessDeniedException("Authentication is required");
        return principal;
    }
    private ShopMembership requireMembership(UUID membershipId, UUID shopId) { return memberships.findByIdAndShop_Id(membershipId,shopId).orElseThrow(()->new ApplicationException("MEMBERSHIP_NOT_FOUND","Shop membership was not found.",HttpStatus.NOT_FOUND)); }
    private ShopResponses.ShopView view(Shop s,String role) { return new ShopResponses.ShopView(s.getId(),s.getName(),s.getPhone(),s.getAddress(),s.getGstin(),s.getCurrency(),s.getTimezone(),s.getFinancialYearStartMonth(),s.getStatus().name(),role,s.getCreatedAt(),s.getUpdatedAt()); }
    private ShopResponses.MemberView memberView(ShopMembership m) { var u=m.getUser(); return new ShopResponses.MemberView(m.getId(),u.getId(),u.getFullName(),u.getEmail(),u.getPhone(),m.getRole().name(),m.getStatus().name(),m.getJoinedAt(),m.getDisabledAt()); }
    private String defaultValue(String value,String fallback){return value==null||value.isBlank()?fallback:value;}
}
