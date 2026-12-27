package com.kirana.catalog.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sku_barcodes")
public class SkuBarcode {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Column(name = "sku_id", nullable = false, updatable = false)
    private UUID skuId;

    @Column(nullable = false, length = 64)
    private String barcode;

    @Enumerated(EnumType.STRING)
    @Column(name = "barcode_type", nullable = false, length = 20)
    private BarcodeType barcodeType;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SkuBarcode() {}

    public SkuBarcode(UUID shopId, UUID skuId, String barcode,
                      BarcodeType barcodeType, boolean primary) {
        this.shopId = shopId;
        this.skuId = skuId;
        this.barcodeType = barcodeType == null ? BarcodeType.OTHER : barcodeType;
        this.barcode = BarcodeRules.normalizeAndValidate(barcode, this.barcodeType);
        this.primary = primary;
    }

    public void makePrimary() { this.primary = true; }
    public void makeSecondary() { this.primary = false; }
    public void deactivate() { this.active = false; this.primary = false; }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getShopId() { return shopId; }
    public UUID getSkuId() { return skuId; }
    public String getBarcode() { return barcode; }
    public BarcodeType getBarcodeType() { return barcodeType; }
    public boolean isPrimary() { return primary; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
