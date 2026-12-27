package com.kirana.shop.domain;

import com.kirana.identity.domain.UserAccount;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shop_invitations")
public class ShopInvitation {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invited_by_user_id", nullable = false)
    private UserAccount invitedBy;
    @Column(length = 255) private String email;
    @Column(length = 15) private String phone;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private ShopRole role;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64) private String tokenHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private InvitationStatus status = InvitationStatus.PENDING;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "accepted_by_user_id") private UserAccount acceptedBy;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected ShopInvitation() {}
    public ShopInvitation(Shop shop, UserAccount invitedBy, String email, String phone, ShopRole role, String tokenHash, Instant expiresAt) {
        this.shop=shop; this.invitedBy=invitedBy; this.email=email; this.phone=phone; this.role=role; this.tokenHash=tokenHash; this.expiresAt=expiresAt; this.status=InvitationStatus.PENDING;
    }
    @PrePersist void onCreate(){Instant now=Instant.now();createdAt=now;updatedAt=now;}
    @PreUpdate void onUpdate(){updatedAt=Instant.now();}
    public void accept(UserAccount user){if(status!=InvitationStatus.PENDING)throw new IllegalStateException("Invitation is not pending");status=InvitationStatus.ACCEPTED;acceptedBy=user;}
    public void revoke(){if(status!=InvitationStatus.PENDING)throw new IllegalStateException("Only pending invitations can be revoked");status=InvitationStatus.REVOKED;}
    public void expire(){if(status==InvitationStatus.PENDING)status=InvitationStatus.EXPIRED;}
    public UUID getId(){return id;} public Shop getShop(){return shop;} public UserAccount getInvitedBy(){return invitedBy;}
    public String getEmail(){return email;} public String getPhone(){return phone;} public ShopRole getRole(){return role;}
    public String getTokenHash(){return tokenHash;} public InvitationStatus getStatus(){return status;} public Instant getExpiresAt(){return expiresAt;}
    public UserAccount getAcceptedBy(){return acceptedBy;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
