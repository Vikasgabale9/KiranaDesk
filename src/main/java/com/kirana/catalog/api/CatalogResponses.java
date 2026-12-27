package com.kirana.catalog.api;

import com.kirana.catalog.domain.BarcodeType;
import com.kirana.catalog.domain.CatalogStatus;
import com.kirana.catalog.domain.PriceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CatalogResponses {
    private CatalogResponses() {}

    public record CategoryView(
            UUID id, String name, String description, CatalogStatus status,
            Instant createdAt, Instant updatedAt
    ) {}

    public record ProductView(
            UUID id, UUID categoryId, String name, String brand,
            String description, String imageUrl, CatalogStatus status,
            Instant createdAt, Instant updatedAt
    ) {}

    public record BarcodeView(
            UUID id, String barcode, BarcodeType barcodeType,
            boolean primary, boolean active, Instant createdAt
    ) {}

    public record UnitConversionView(
            UUID id, String unitCode, String baseUnitCode,
            BigDecimal toBaseFactor, boolean defaultUnit,
            boolean active, Instant createdAt
    ) {}

    public record SkuView(
            UUID id, UUID productId, String skuCode, String displayName,
            String baseUnitCode, String defaultUnitCode,
            BigDecimal purchasePrice, BigDecimal sellingPrice,
            BigDecimal minimumSellingPrice, String hsnCode,
            BigDecimal gstRate, boolean taxInclusive, CatalogStatus status,
            List<BarcodeView> barcodes, List<UnitConversionView> conversions,
            Instant createdAt, Instant updatedAt
    ) {}

    public record PriceHistoryView(
            UUID id, PriceType priceType, BigDecimal amount,
            UUID changedByUserId, Instant effectiveAt
    ) {}
}
