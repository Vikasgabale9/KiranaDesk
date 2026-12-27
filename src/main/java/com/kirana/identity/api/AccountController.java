package com.kirana.identity.api;

import com.kirana.common.response.ApiResponse;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.identity.application.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me")
public class AccountController {
    private final AccountService service;
    public AccountController(AccountService service){this.service=service;}
    @GetMapping("/profile")
    public ApiResponse<IdentityResponses.UserView> profile(@AuthenticationPrincipal KiranaPrincipal principal,HttpServletRequest request){
        return ApiResponse.success("Profile retrieved successfully.",service.getProfile(principal.userId()),request.getRequestURI());
    }
    @PutMapping("/profile")
    public ApiResponse<IdentityResponses.UserView> update(@AuthenticationPrincipal KiranaPrincipal principal,@Valid @RequestBody IdentityRequests.UpdateProfileRequest body,HttpServletRequest request){
        return ApiResponse.success("Profile updated successfully.",service.updateProfile(principal.userId(),body),request.getRequestURI());
    }
    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal KiranaPrincipal principal,@Valid @RequestBody IdentityRequests.ChangePasswordRequest body,HttpServletRequest request){
        service.changePassword(principal.userId(),body);
        return ApiResponse.success("Password changed successfully.",request.getRequestURI());
    }
}
