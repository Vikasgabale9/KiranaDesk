package com.kirana.identity.api;

import jakarta.validation.constraints.*;
import com.kirana.common.validation.ValidPassword;

public final class IdentityRequests {
    private IdentityRequests() {}

    public record RegisterRequest(
            @NotBlank @Size(max = 120) String fullName,
            @Email @Size(max = 255) String email,
            @Pattern(regexp = "^\\+?[1-9][0-9]{7,14}$", message = "Phone must be in international format") @Size(max = 15) String phone,
            @NotBlank @ValidPassword String password,
            @NotBlank @Size(max = 150) String shopName,
            @Pattern(regexp = "^\\+?[1-9][0-9]{7,14}$", message = "Shop phone must be in international format") @Size(max = 15) String shopPhone,
            @Size(max = 1000) String shopAddress
    ) {
        @AssertTrue(message = "Provide at least an email address or phone number")
        public boolean isLoginIdentifierProvided() { return (email != null && !email.isBlank()) || (phone != null && !phone.isBlank()); }
    }

    public record LoginRequest(@NotBlank @Size(max = 255) String identifier, @NotBlank @Size(max = 72) String password) {}
    public record RefreshTokenRequest(@NotBlank String refreshToken) {}
    public record LogoutRequest(String refreshToken) {}
    public record SwitchShopRequest(@NotNull java.util.UUID shopId) {}
    public record UpdateProfileRequest(@NotBlank @Size(max = 120) String fullName) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @ValidPassword String newPassword) {}
}
