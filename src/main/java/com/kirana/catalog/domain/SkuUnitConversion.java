package com.kirana.catalog.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sku_unit_conversions")
public class SkuUnitConversion {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Column(name = "sku_id", nullable = false, updatable = false)
    private UUID skuId;

    @Column(name = "unit_code", nullable = false, length = 12)
    private String unitCode;

    @Column(name = "to_base_factor", nullable = false, precision = 20, scale = 6)
    private BigDecimal toBaseFactor;

    @Column(name = "is_default", nullable = false)
    private boolean defaultUnit;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SkuUnitConversion() {}

    public SkuUnitConversion(UUID shopId, UUID skuId, String unitCode,
                             BigDecimal toBaseFactor, boolean defaultUnit) {
        this.shopId = shopId;
        this.skuId = skuId;
        if (unitCode == null || !unitCode.trim().matches("[A-Za-z][A-Za-z0-9_-]{0,11}")) {
            throw new IllegalArgumentException("Unit code must contain 1 to 12 valid characters.");
        }
        if (toBaseFactor == null || toBaseFactor.signum() <= 0) {
            throw new IllegalArgumentException("Unit conversion factor must be greater than zero.");
        }
        this.unitCode = unitCode.trim().toUpperCase();
        this.toBaseFactor = toBaseFactor;
        this.defaultUnit = defaultUnit;
    }

    public void deactivate() {
        if (defaultUnit) {
            throw new IllegalStateException("The default selling unit cannot be deactivated.");
        }
        active = false;
    }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getShopId() { return shopId; }
    public UUID getSkuId() { return skuId; }
    public String getUnitCode() { return unitCode; }
    public BigDecimal getToBaseFactor() { return toBaseFactor; }
    public boolean isDefaultUnit() { return defaultUnit; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
