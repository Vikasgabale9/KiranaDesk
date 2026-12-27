package com.kirana.shop.api;

import java.time.Instant;
import java.util.UUID;

public final class ShopResponses {
    private ShopResponses() {}
    public record ShopView(UUID id, String name, String phone, String address, String gstin, String currency,
            String timezone, int financialYearStartMonth, String status, String role, Instant createdAt, Instant updatedAt) {}
    public record MemberView(UUID membershipId, UUID userId, String fullName, String email, String phone,
            String role, String status, Instant joinedAt, Instant disabledAt) {}
    public record AuditView(UUID id, UUID shopId, UUID actorUserId, String action, String entityType,
            UUID entityId, String details, Instant createdAt) {}
    public record InvitationCreatedView(UUID invitationId, String invitationToken, String email, String phone,
            String role, String status, Instant expiresAt) {}
    public record InvitationView(UUID invitationId, String email, String phone, String role, String status,
            Instant expiresAt, Instant createdAt) {}
}
