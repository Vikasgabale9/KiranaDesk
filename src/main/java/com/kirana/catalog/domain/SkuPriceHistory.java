package com.kirana.catalog.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sku_price_history")
public class SkuPriceHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Column(name = "sku_id", nullable = false, updatable = false)
    private UUID skuId;

    @Enumerated(EnumType.STRING)
    @Column(name = "price_type", nullable = false, length = 24, updatable = false)
    private PriceType priceType;

    @Column(nullable = false, precision = 19, scale = 4, updatable = false)
    private BigDecimal amount;

    @Column(name = "changed_by_user_id", nullable = false, updatable = false)
    private UUID changedByUserId;

    @Column(name = "effective_at", nullable = false, updatable = false)
    private Instant effectiveAt;

    protected SkuPriceHistory() {}

    public SkuPriceHistory(UUID shopId, UUID skuId, PriceType priceType,
                           BigDecimal amount, UUID changedByUserId) {
        this.shopId = shopId;
        this.skuId = skuId;
        this.priceType = priceType;
        this.amount = amount;
        this.changedByUserId = changedByUserId;
    }

    @PrePersist
    void onCreate() { effectiveAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getShopId() { return shopId; }
    public UUID getSkuId() { return skuId; }
    public PriceType getPriceType() { return priceType; }
    public BigDecimal getAmount() { return amount; }
    public UUID getChangedByUserId() { return changedByUserId; }
    public Instant getEffectiveAt() { return effectiveAt; }
}
