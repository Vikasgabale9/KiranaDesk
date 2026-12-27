package com.kirana.identity.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class IdentityResponses {
    private IdentityResponses() {}
    public record UserView(UUID id, String fullName, String email, String phone, boolean mustChangePassword, Instant lastLoginAt) {}
    public record ShopView(UUID id, String name, String phone, String address, String gstin, String currency,
            String timezone, int financialYearStartMonth, String status, String role) {}
    public record AuthView(String accessToken, String refreshToken, String tokenType, long expiresInSeconds,
            long refreshExpiresInSeconds, UserView user, ShopView activeShop, List<ShopView> shops) {}
    public record MessageView(String message) {}
}
