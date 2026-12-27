package com.kirana.shop.domain;

import com.kirana.identity.domain.UserAccount;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shop_users", uniqueConstraints = @UniqueConstraint(name = "uq_shop_users_shop_user", columnNames = {"shop_id", "user_id"}))
public class ShopMembership {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShopRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MembershipStatus status = MembershipStatus.ACTIVE;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "disabled_at")
    private Instant disabledAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private UserAccount createdBy;

    protected ShopMembership() {}

    public ShopMembership(Shop shop, UserAccount user, ShopRole role, UserAccount createdBy) {
        this.shop = shop;
        this.user = user;
        this.role = role;
        this.createdBy = createdBy;
        this.status = MembershipStatus.ACTIVE;
    }

    @PrePersist
    void onCreate() { Instant now = Instant.now(); joinedAt = now; updatedAt = now; }
    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public void changeRole(ShopRole role) { this.role = role; }
    public void disable() { status = MembershipStatus.DISABLED; disabledAt = Instant.now(); }
    public void activate() { status = MembershipStatus.ACTIVE; disabledAt = null; }
    public UUID getId() { return id; }
    public Shop getShop() { return shop; }
    public UserAccount getUser() { return user; }
    public ShopRole getRole() { return role; }
    public MembershipStatus getStatus() { return status; }
    public Instant getJoinedAt() { return joinedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getDisabledAt() { return disabledAt; }
}
