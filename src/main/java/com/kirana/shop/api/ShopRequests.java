package com.kirana.shop.api;

import com.kirana.common.validation.ValidPassword;

import jakarta.validation.constraints.*;
import java.time.ZoneId;

public final class ShopRequests {
    private ShopRequests() {}
    public record CreateShopRequest(@NotBlank @Size(max=150) String name,
            @Pattern(regexp="^\\+?[1-9][0-9]{7,14}$", message="Phone must be in international format") @Size(max=15) String phone,
            @Size(max=2000) String address, @Pattern(regexp="^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][A-Z0-9]Z[A-Z0-9]$") String gstin,
            @Pattern(regexp="^[A-Z]{3}$") String currency, @NotBlank @Size(max=50) String timezone,
            @Min(1) @Max(12) int financialYearStartMonth) {
        @AssertTrue(message="Timezone must be a valid time-zone identifier")
        public boolean isTimezoneValid(){try{ZoneId.of(timezone);return true;}catch(RuntimeException ex){return false;}}
    }
    public record UpdateShopRequest(@NotBlank @Size(max=150) String name,
            @Pattern(regexp="^\\+?[1-9][0-9]{7,14}$", message="Phone must be in international format") @Size(max=15) String phone,
            @Size(max=2000) String address, @Pattern(regexp="^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][A-Z0-9]Z[A-Z0-9]$") String gstin,
            @NotBlank @Pattern(regexp="^[A-Z]{3}$") String currency, @NotBlank @Size(max=50) String timezone,
            @Min(1) @Max(12) int financialYearStartMonth) {
        @AssertTrue(message="Timezone must be a valid time-zone identifier")
        public boolean isTimezoneValid(){try{ZoneId.of(timezone);return true;}catch(RuntimeException ex){return false;}}
    }
    public record AddMemberRequest(
            @Email @Size(max=255) String email,
            @Pattern(regexp="^\\+?[1-9][0-9]{7,14}$", message="Phone must be in international format") @Size(max=15) String phone,
            @NotNull com.kirana.shop.domain.ShopRole role) {
        @AssertTrue(message="Provide an email address or phone number")
        public boolean isLoginIdentifierProvided(){return (email!=null&&!email.isBlank())||(phone!=null&&!phone.isBlank());}
    }
    public record CreateInvitationRequest(
            @Email @Size(max=255) String email,
            @Pattern(regexp="^\\+?[1-9][0-9]{7,14}$", message="Phone must be in international format") @Size(max=15) String phone,
            @NotNull com.kirana.shop.domain.ShopRole role) {
        @AssertTrue(message="Provide an email address or phone number")
        public boolean isLoginIdentifierProvided(){return (email!=null&&!email.isBlank())||(phone!=null&&!phone.isBlank());}
    }
    public record AcceptInvitationRequest(@NotBlank @Size(max=100) String token,
            @NotBlank @Size(max=120) String fullName,
            @NotBlank @ValidPassword String password) {}
    public record ChangeRoleRequest(@NotNull com.kirana.shop.domain.ShopRole role) {}
    public record ChangeMemberStatusRequest(@NotNull com.kirana.shop.domain.MembershipStatus status) {}
}
