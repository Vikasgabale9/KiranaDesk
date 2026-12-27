package com.kirana.shop.api;

import com.kirana.common.response.ApiResponse;
import com.kirana.common.exception.ApplicationException;
import org.springframework.http.HttpStatus;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.shop.application.ShopService;
import com.kirana.shop.application.ShopInvitationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shops")
public class ShopController {
    private final ShopService service;
    private final ShopInvitationService invitations;
    public ShopController(ShopService service,ShopInvitationService invitations){this.service=service;this.invitations=invitations;}
    @GetMapping
    public ApiResponse<List<ShopResponses.ShopView>> list(@AuthenticationPrincipal KiranaPrincipal p,HttpServletRequest r){return ApiResponse.success("Shops retrieved successfully.",service.listShops(p.userId()),r.getRequestURI());}
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<ShopResponses.ShopView> create(@AuthenticationPrincipal KiranaPrincipal p,@Valid @RequestBody ShopRequests.CreateShopRequest b,HttpServletRequest r){return ApiResponse.success("Shop created successfully.",service.createShop(p.userId(),b),r.getRequestURI());}
    @GetMapping("/inactive")
    public ApiResponse<List<ShopResponses.ShopView>> inactive(@AuthenticationPrincipal KiranaPrincipal p,HttpServletRequest r){return ApiResponse.success("Inactive owned shops retrieved successfully.",service.listInactiveOwnedShops(p.userId()),r.getRequestURI());}
    @PostMapping("/{shopId}/reactivate")
    public ApiResponse<ShopResponses.ShopView> reactivate(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,HttpServletRequest r){return ApiResponse.success("Shop reactivated successfully. Select it to continue.",service.reactivateShop(p.userId(),shopId),r.getRequestURI());}
    @GetMapping("/{shopId}")
    public ApiResponse<ShopResponses.ShopView> get(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,HttpServletRequest r){return ApiResponse.success("Shop retrieved successfully.",service.getShop(p.userId(),shopId),r.getRequestURI());}
    @PutMapping("/{shopId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ShopResponses.ShopView> update(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,@Valid @RequestBody ShopRequests.UpdateShopRequest b,HttpServletRequest r){return ApiResponse.success("Shop updated successfully.",service.updateShop(p.userId(),shopId,b),r.getRequestURI());}
    @DeleteMapping("/{shopId}")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<Void> deactivate(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,HttpServletRequest r){service.deactivateShop(p.userId(),shopId);return ApiResponse.success("Shop deactivated successfully.",r.getRequestURI());}
    @GetMapping("/{shopId}/members")
    public ApiResponse<List<ShopResponses.MemberView>> members(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,HttpServletRequest r){return ApiResponse.success("Shop members retrieved successfully.",service.listMembers(p.userId(),shopId),r.getRequestURI());}
    @PostMapping("/{shopId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ShopResponses.MemberView> addMember(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,@Valid @RequestBody ShopRequests.AddMemberRequest b,HttpServletRequest r){return ApiResponse.success("Shop member added successfully.",service.addMember(p.userId(),shopId,b),r.getRequestURI());}
    @GetMapping("/{shopId}/invitations")
    public ApiResponse<List<ShopResponses.InvitationView>> invitations(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,HttpServletRequest r){return ApiResponse.success("Shop invitations retrieved successfully.",invitations.list(p.userId(),shopId),r.getRequestURI());}
    @PostMapping("/{shopId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ShopResponses.InvitationCreatedView> createInvitation(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,@Valid @RequestBody ShopRequests.CreateInvitationRequest b,HttpServletRequest r,HttpServletResponse response){response.setHeader("Cache-Control","no-store");return ApiResponse.success("Employee invitation created. Share the token securely; it is shown only once.",invitations.create(p.userId(),shopId,b),r.getRequestURI());}
    @DeleteMapping("/{shopId}/invitations/{invitationId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Void> revokeInvitation(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,@PathVariable UUID invitationId,HttpServletRequest r){invitations.revoke(p.userId(),shopId,invitationId);return ApiResponse.success("Invitation revoked successfully.",r.getRequestURI());}
    @PatchMapping("/{shopId}/members/{membershipId}/role")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<ShopResponses.MemberView> changeRole(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,@PathVariable UUID membershipId,@Valid @RequestBody ShopRequests.ChangeRoleRequest b,HttpServletRequest r){return ApiResponse.success("Member role updated successfully.",service.changeMemberRole(p.userId(),shopId,membershipId,b.role()),r.getRequestURI());}
    @PatchMapping("/{shopId}/members/{membershipId}/status")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ShopResponses.MemberView> changeStatus(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,@PathVariable UUID membershipId,@Valid @RequestBody ShopRequests.ChangeMemberStatusRequest b,HttpServletRequest r){return ApiResponse.success("Member status updated successfully.",service.changeMemberStatus(p.userId(),shopId,membershipId,b.status()),r.getRequestURI());}
    @GetMapping("/{shopId}/audit")
    public ApiResponse<Page<ShopResponses.AuditView>> audit(@AuthenticationPrincipal KiranaPrincipal p,@PathVariable UUID shopId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,HttpServletRequest r){
        if(page<0||size<1||size>100) throw new ApplicationException("INVALID_PAGE_REQUEST","Page must be zero or greater and size must be between 1 and 100.",HttpStatus.BAD_REQUEST);
        return ApiResponse.success("Audit history retrieved successfully.",service.auditHistory(p.userId(),shopId,PageRequest.of(page,size,Sort.by(Sort.Direction.DESC,"createdAt"))),r.getRequestURI());
    }
}
