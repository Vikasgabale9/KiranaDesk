package com.kirana.identity.api;

import com.kirana.common.response.ApiResponse;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.identity.application.AuthService;
import com.kirana.shop.application.ShopInvitationService;
import com.kirana.shop.api.ShopRequests;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final ShopInvitationService invitations;
    public AuthController(AuthService authService,ShopInvitationService invitations){this.authService=authService;this.invitations=invitations;}
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<IdentityResponses.AuthView> register(@Valid @RequestBody IdentityRequests.RegisterRequest request,HttpServletRequest http,HttpServletResponse response){
        response.setHeader("Cache-Control","no-store");
        return ApiResponse.success("Account and shop created successfully.",authService.register(request),http.getRequestURI());
    }
    @PostMapping("/login")
    public ApiResponse<IdentityResponses.AuthView> login(@Valid @RequestBody IdentityRequests.LoginRequest request,HttpServletRequest http,HttpServletResponse response){
        response.setHeader("Cache-Control","no-store");
        return ApiResponse.success("Login successful.",authService.login(request),http.getRequestURI());
    }
    @PostMapping("/refresh")
    public ApiResponse<IdentityResponses.AuthView> refresh(@Valid @RequestBody IdentityRequests.RefreshTokenRequest request,HttpServletRequest http,HttpServletResponse response){
        response.setHeader("Cache-Control","no-store");
        return ApiResponse.success("Session refreshed.",authService.refresh(request),http.getRequestURI());
    }
    @PostMapping("/logout")
    public ApiResponse<IdentityResponses.MessageView> logout(@RequestBody(required = false) IdentityRequests.LogoutRequest request,HttpServletRequest http,HttpServletResponse response){
        response.setHeader("Cache-Control","no-store");
        authService.logout(request == null ? null : request.refreshToken());
        return ApiResponse.success("Signed out.",new IdentityResponses.MessageView("Signed out."),http.getRequestURI());
    }
    @PostMapping("/accept-invitation")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<IdentityResponses.AuthView> acceptInvitation(@Valid @RequestBody ShopRequests.AcceptInvitationRequest request,HttpServletRequest http,HttpServletResponse response){
        response.setHeader("Cache-Control","no-store");
        return ApiResponse.success("Invitation accepted and employee account created successfully.",invitations.accept(request),http.getRequestURI());
    }
    @PostMapping("/switch-shop")
    public ApiResponse<IdentityResponses.AuthView> switchShop(@AuthenticationPrincipal KiranaPrincipal principal,@Valid @RequestBody IdentityRequests.SwitchShopRequest request,HttpServletRequest http,HttpServletResponse response){
        response.setHeader("Cache-Control","no-store");
        return ApiResponse.success("Active shop changed successfully.",authService.switchShop(principal.userId(),request.shopId()),http.getRequestURI());
    }
}
