package com.kirana.catalog.api;

import com.kirana.catalog.domain.BarcodeType;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

public final class CatalogRequests {
    private CatalogRequests() {}

    public record CategoryRequest(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 500) String description
    ) {}

    public record ProductRequest(
            UUID categoryId,
            @NotBlank @Size(max = 160) String name,
            @Size(max = 120) String brand,
            @Size(max = 1000) String description,
            @Size(max = 1000) String imageUrl
    ) {}

    public record CreateSkuRequest(
            @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9._/-]+") String skuCode,
            @NotBlank @Size(max = 160) String displayName,
            @NotBlank @Size(max = 12) @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]*") String baseUnitCode,
            @NotBlank @Size(max = 12) @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]*") String defaultUnitCode,
            @NotNull @DecimalMin("0.000001") @Digits(integer = 14, fraction = 6)
            BigDecimal defaultUnitToBaseFactor,
            @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal purchasePrice,
            @NotNull @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal sellingPrice,
            @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal minimumSellingPrice,
            @Pattern(regexp = "[0-9]{4}|[0-9]{6}|[0-9]{8}") String hsnCode,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") @Digits(integer = 3, fraction = 2)
            BigDecimal gstRate,
            boolean taxInclusive,
            @Size(min = 3, max = 64) @Pattern(regexp = "[A-Za-z0-9._/-]+") String barcode,
            BarcodeType barcodeType
    ) {}

    public record UpdateSkuDetailsRequest(
            @NotBlank @Size(max = 160) String displayName,
            @Pattern(regexp = "[0-9]{4}|[0-9]{6}|[0-9]{8}") String hsnCode,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") @Digits(integer = 3, fraction = 2)
            BigDecimal gstRate,
            boolean taxInclusive
    ) {}

    public record UpdatePricesRequest(
            @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal purchasePrice,
            @NotNull @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal sellingPrice,
            @DecimalMin("0.0") @Digits(integer = 15, fraction = 4) BigDecimal minimumSellingPrice
    ) {}

    public record AddBarcodeRequest(
            @NotBlank @Size(min = 3, max = 64) @Pattern(regexp = "[A-Za-z0-9._/-]+") String barcode,
            @NotNull BarcodeType barcodeType,
            boolean primary
    ) {}

    public record AddUnitConversionRequest(
            @NotBlank @Size(max = 12) @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]*") String unitCode,
            @NotNull @DecimalMin("0.000001") @Digits(integer = 14, fraction = 6)
            BigDecimal toBaseFactor
    ) {}
}
