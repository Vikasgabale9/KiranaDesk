package com.kirana.catalog.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "skus")
public class Sku {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "sku_code", nullable = false, length = 64, updatable = false)
    private String skuCode;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(name = "base_unit_code", nullable = false, length = 12, updatable = false)
    private String baseUnitCode;

    @Column(name = "default_unit_code", nullable = false, length = 12, updatable = false)
    private String defaultUnitCode;

    @Column(name = "purchase_price", precision = 19, scale = 4)
    private BigDecimal purchasePrice;

    @Column(name = "selling_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal sellingPrice;

    @Column(name = "minimum_selling_price", precision = 19, scale = 4)
    private BigDecimal minimumSellingPrice;

    @Column(name = "hsn_code", length = 8)
    private String hsnCode;

    @Column(name = "gst_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstRate;

    @Column(name = "tax_inclusive", nullable = false)
    private boolean taxInclusive;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CatalogStatus status = CatalogStatus.ACTIVE;

    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Sku() {}

    public Sku(UUID shopId, UUID productId, UUID actorId, String skuCode,
               String displayName, String baseUnitCode, String defaultUnitCode,
               BigDecimal purchasePrice, BigDecimal sellingPrice,
               BigDecimal minimumSellingPrice, String hsnCode,
               BigDecimal gstRate, boolean taxInclusive) {
        this.shopId = shopId;
        this.productId = productId;
        this.createdByUserId = actorId;
        this.skuCode = normalizeCode(skuCode);
        this.baseUnitCode = normalizeUnit(baseUnitCode);
        this.defaultUnitCode = normalizeUnit(defaultUnitCode);
        updateDetails(displayName, hsnCode, gstRate, taxInclusive);
        updatePrices(purchasePrice, sellingPrice, minimumSellingPrice);
    }

    public void updateDetails(String displayName, String hsnCode,
                              BigDecimal gstRate, boolean taxInclusive) {
        if (displayName == null || displayName.isBlank() || displayName.trim().length() > 160) {
            throw new IllegalArgumentException("SKU display name is required and must not exceed 160 characters.");
        }
        if (hsnCode != null && !hsnCode.isBlank() && !hsnCode.trim().matches("[0-9]{4}|[0-9]{6}|[0-9]{8}")) {
            throw new IllegalArgumentException("HSN code must contain 4, 6 or 8 digits.");
        }
        if (gstRate == null || gstRate.signum() < 0 || gstRate.compareTo(new BigDecimal("100.00")) > 0) {
            throw new IllegalArgumentException("GST rate must be between 0 and 100.");
        }
        this.displayName = displayName.trim();
        this.hsnCode = hsnCode == null || hsnCode.isBlank() ? null : hsnCode.trim();
        this.gstRate = gstRate;
        this.taxInclusive = taxInclusive;
    }

    public void updatePrices(BigDecimal purchasePrice, BigDecimal sellingPrice,
                             BigDecimal minimumSellingPrice) {
        requireNonNegative(purchasePrice, "Purchase price");
        requireNonNegative(sellingPrice, "Selling price");
        requireNonNegative(minimumSellingPrice, "Minimum selling price");
        if (sellingPrice == null) {
            throw new IllegalArgumentException("Selling price is required.");
        }
        if (minimumSellingPrice != null && minimumSellingPrice.compareTo(sellingPrice) > 0) {
            throw new IllegalArgumentException("Minimum selling price cannot exceed selling price.");
        }
        this.purchasePrice = purchasePrice;
        this.sellingPrice = sellingPrice;
        this.minimumSellingPrice = minimumSellingPrice;
    }

    public void archive() { this.status = CatalogStatus.ARCHIVED; }

    private static void requireNonNegative(BigDecimal value, String label) {
        if (value != null && value.signum() < 0) {
            throw new IllegalArgumentException(label + " cannot be negative.");
        }
    }

    private static String normalizeCode(String value) {
        if (value == null || value.isBlank() || value.trim().length() > 64) {
            throw new IllegalArgumentException("SKU code is required and must not exceed 64 characters.");
        }
        return value.trim().toUpperCase();
    }

    private static String normalizeUnit(String value) {
        if (value == null || !value.trim().matches("[A-Za-z][A-Za-z0-9_-]{0,11}")) {
            throw new IllegalArgumentException("Unit code must contain 1 to 12 letters, digits, underscores or hyphens.");
        }
        return value.trim().toUpperCase();
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getShopId() { return shopId; }
    public UUID getProductId() { return productId; }
    public String getSkuCode() { return skuCode; }
    public String getDisplayName() { return displayName; }
    public String getBaseUnitCode() { return baseUnitCode; }
    public String getDefaultUnitCode() { return defaultUnitCode; }
    public BigDecimal getPurchasePrice() { return purchasePrice; }
    public BigDecimal getSellingPrice() { return sellingPrice; }
    public BigDecimal getMinimumSellingPrice() { return minimumSellingPrice; }
    public String getHsnCode() { return hsnCode; }
    public BigDecimal getGstRate() { return gstRate; }
    public boolean isTaxInclusive() { return taxInclusive; }
    public CatalogStatus getStatus() { return status; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
