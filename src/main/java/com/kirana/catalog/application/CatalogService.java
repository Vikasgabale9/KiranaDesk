package com.kirana.catalog.application;

import com.kirana.audit.application.AuditService;
import com.kirana.catalog.api.CatalogRequests;
import com.kirana.catalog.api.CatalogResponses;
import com.kirana.catalog.domain.*;
import com.kirana.catalog.infrastructure.*;
import com.kirana.common.exception.ConflictException;
import com.kirana.common.exception.ResourceNotFoundException;
import com.kirana.common.security.ShopScopeGuard;
import com.kirana.common.security.KiranaPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
public class CatalogService {
    private static final BigDecimal ONE = BigDecimal.ONE;

    private final ProductCategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final SkuRepository skuRepository;
    private final SkuBarcodeRepository barcodeRepository;
    private final SkuUnitConversionRepository conversionRepository;
    private final SkuPriceHistoryRepository priceHistoryRepository;
    private final ShopScopeGuard shopScopeGuard;
    private final AuditService auditService;

    public CatalogService(
            ProductCategoryRepository categoryRepository,
            ProductRepository productRepository,
            SkuRepository skuRepository,
            SkuBarcodeRepository barcodeRepository,
            SkuUnitConversionRepository conversionRepository,
            SkuPriceHistoryRepository priceHistoryRepository,
            ShopScopeGuard shopScopeGuard,
            AuditService auditService
    ) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.skuRepository = skuRepository;
        this.barcodeRepository = barcodeRepository;
        this.conversionRepository = conversionRepository;
        this.priceHistoryRepository = priceHistoryRepository;
        this.shopScopeGuard = shopScopeGuard;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<CatalogResponses.CategoryView> listCategories(
            boolean includeArchived, Pageable pageable) {
        UUID shopId = activeShop();
        Page<ProductCategory> categories = includeArchived
                ? categoryRepository.findAllByShopIdOrderByNameAsc(shopId, pageable)
                : categoryRepository.findAllByShopIdAndStatusOrderByNameAsc(
                        shopId, CatalogStatus.ACTIVE, pageable);
        return categories.map(this::toCategoryView);
    }

    public CatalogResponses.CategoryView createCategory(
            UUID actorId, CatalogRequests.CategoryRequest request) {
        UUID shopId = activeShop();
        String name = request.name().trim();
        if (categoryRepository.existsByShopIdAndNameIgnoreCaseAndStatus(
                shopId, name, CatalogStatus.ACTIVE)) {
            throw new ConflictException("An active category with this name already exists.");
        }
        ProductCategory category = categoryRepository.save(
                new ProductCategory(shopId, actorId, name, request.description()));
        audit(shopId, actorId, "CATEGORY_CREATED", "PRODUCT_CATEGORY", category.getId(), name);
        return toCategoryView(category);
    }

    public CatalogResponses.CategoryView updateCategory(
            UUID actorId, UUID categoryId, CatalogRequests.CategoryRequest request) {
        UUID shopId = activeShop();
        ProductCategory category = requireCategory(shopId, categoryId);
        if (category.getStatus() != CatalogStatus.ACTIVE) {
            throw new ConflictException("Archived categories cannot be edited.");
        }
        String name = request.name().trim();
        if (!category.getName().equalsIgnoreCase(name)
                && categoryRepository.existsByShopIdAndNameIgnoreCaseAndStatus(
                        shopId, name, CatalogStatus.ACTIVE)) {
            throw new ConflictException("An active category with this name already exists.");
        }
        category.update(name, request.description());
        audit(shopId, actorId, "CATEGORY_UPDATED", "PRODUCT_CATEGORY", categoryId, name);
        return toCategoryView(category);
    }

    public void archiveCategory(UUID actorId, UUID categoryId) {
        UUID shopId = activeShop();
        ProductCategory category = requireCategory(shopId, categoryId);
        if (category.getStatus() == CatalogStatus.ARCHIVED) return;
        category.archive();
        audit(shopId, actorId, "CATEGORY_ARCHIVED", "PRODUCT_CATEGORY", categoryId, category.getName());
    }

    @Transactional(readOnly = true)
    public Page<CatalogResponses.ProductView> listProducts(
            UUID categoryId, boolean includeArchived, String query, Pageable pageable) {
        UUID shopId = activeShop();
        if (categoryId != null) requireCategory(shopId, categoryId);
        String term = query == null ? "" : query.trim();
        if (term.length() > 100) {
            throw new IllegalArgumentException("Search text must not exceed 100 characters.");
        }
        return productRepository.searchCatalog(
                shopId, categoryId, includeArchived, CatalogStatus.ACTIVE, term, pageable
        ).map(this::toProductView);
    }

    @Transactional(readOnly = true)
    public CatalogResponses.ProductView getProduct(UUID productId) {
        return toProductView(requireProduct(activeShop(), productId));
    }

    public CatalogResponses.ProductView createProduct(
            UUID actorId, CatalogRequests.ProductRequest request) {
        UUID shopId = activeShop();
        validateCategory(shopId, request.categoryId());
        Product product = productRepository.save(new Product(
                shopId, actorId, request.categoryId(), request.name(),
                request.brand(), request.description(), request.imageUrl()
        ));
        audit(shopId, actorId, "PRODUCT_CREATED", "PRODUCT", product.getId(), product.getName());
        return toProductView(product);
    }

    public CatalogResponses.ProductView updateProduct(
            UUID actorId, UUID productId, CatalogRequests.ProductRequest request) {
        UUID shopId = activeShop();
        Product product = requireProduct(shopId, productId);
        requireActive(product.getStatus(), "Archived products cannot be edited.");
        validateCategory(shopId, request.categoryId());
        product.update(request.categoryId(), request.name(), request.brand(),
                request.description(), request.imageUrl());
        audit(shopId, actorId, "PRODUCT_UPDATED", "PRODUCT", productId, product.getName());
        return toProductView(product);
    }

    public void archiveProduct(UUID actorId, UUID productId) {
        UUID shopId = activeShop();
        Product product = requireProduct(shopId, productId);
        if (product.getStatus() == CatalogStatus.ARCHIVED) return;
        product.archive();
        List<Sku> skus = skuRepository.findAllByShopIdAndProductIdOrderBySkuCodeAsc(shopId, productId);
        for (Sku sku : skus) {
            if (sku.getStatus() == CatalogStatus.ACTIVE) {
                sku.archive();
                deactivateBarcodes(shopId, sku.getId());
            }
        }
        audit(shopId, actorId, "PRODUCT_ARCHIVED", "PRODUCT", productId, product.getName());
    }

    @Transactional(readOnly = true)
    public Page<CatalogResponses.SkuView> listSkus(
            UUID productId, boolean includeArchived, Pageable pageable) {
        UUID shopId = activeShop();
        requireProduct(shopId, productId);
        Page<Sku> skus = includeArchived
                ? skuRepository.findAllByShopIdAndProductIdOrderBySkuCodeAsc(
                        shopId, productId, pageable)
                : skuRepository.findAllByShopIdAndProductIdAndStatusOrderBySkuCodeAsc(
                        shopId, productId, CatalogStatus.ACTIVE, pageable);
        return skus.map(this::toSkuView);
    }

    @Transactional(readOnly = true)
    public CatalogResponses.SkuView getSku(UUID skuId) {
        return toSkuView(requireSku(activeShop(), skuId));
    }

    public CatalogResponses.SkuView createSku(
            UUID actorId, UUID productId, CatalogRequests.CreateSkuRequest request) {
        UUID shopId = activeShop();
        Product product = requireProduct(shopId, productId);
        requireActive(product.getStatus(), "SKUs cannot be added to an archived product.");

        String skuCode = request.skuCode().trim().toUpperCase();
        if (skuRepository.existsByShopIdAndSkuCodeIgnoreCase(shopId, skuCode)) {
            throw new ConflictException("A SKU with this code already exists in this shop.");
        }
        String baseUnit = request.baseUnitCode().trim().toUpperCase();
        String defaultUnit = request.defaultUnitCode().trim().toUpperCase();
        if (baseUnit.equals(defaultUnit)
                && request.defaultUnitToBaseFactor().compareTo(ONE) != 0) {
            throw new IllegalArgumentException(
                    "The conversion factor must be 1 when the default unit is the base unit.");
        }
        validateBarcodeAvailable(shopId, request.barcode());

        Sku sku = skuRepository.save(new Sku(
                shopId, productId, actorId, skuCode, request.displayName(),
                baseUnit, defaultUnit, request.purchasePrice(), request.sellingPrice(),
                request.minimumSellingPrice(), request.hsnCode(), request.gstRate(),
                request.taxInclusive()
        ));

        conversionRepository.save(new SkuUnitConversion(
                shopId, sku.getId(), baseUnit, ONE, baseUnit.equals(defaultUnit)));
        if (!baseUnit.equals(defaultUnit)) {
            conversionRepository.save(new SkuUnitConversion(
                    shopId, sku.getId(), defaultUnit,
                    request.defaultUnitToBaseFactor(), true));
        }

        recordInitialPrices(sku, actorId);
        if (request.barcode() != null && !request.barcode().isBlank()) {
            SkuBarcode barcode = new SkuBarcode(
                    shopId, sku.getId(), request.barcode(),
                    request.barcodeType(), true);
            barcodeRepository.save(barcode);
        }
        audit(shopId, actorId, "SKU_CREATED", "SKU", sku.getId(), skuCode);
        return toSkuView(sku);
    }

    public CatalogResponses.SkuView updateSkuDetails(
            UUID actorId, UUID skuId, CatalogRequests.UpdateSkuDetailsRequest request) {
        UUID shopId = activeShop();
        Sku sku = requireSku(shopId, skuId);
        requireActive(sku.getStatus(), "Archived SKUs cannot be edited.");
        sku.updateDetails(request.displayName(), request.hsnCode(),
                request.gstRate(), request.taxInclusive());
        audit(shopId, actorId, "SKU_DETAILS_UPDATED", "SKU", skuId, sku.getSkuCode());
        return toSkuView(sku);
    }

    public CatalogResponses.SkuView updatePrices(
            UUID actorId, UUID skuId, CatalogRequests.UpdatePricesRequest request) {
        UUID shopId = activeShop();
        Sku sku = requireSku(shopId, skuId);
        requireActive(sku.getStatus(), "Archived SKUs cannot be repriced.");

        BigDecimal oldPurchase = sku.getPurchasePrice();
        BigDecimal oldSelling = sku.getSellingPrice();
        BigDecimal oldMinimum = sku.getMinimumSellingPrice();

        BigDecimal requestedPurchase = request.purchasePrice() == null
                ? oldPurchase : request.purchasePrice();
        BigDecimal requestedMinimum = request.minimumSellingPrice() == null
                ? oldMinimum : request.minimumSellingPrice();
        sku.updatePrices(requestedPurchase, request.sellingPrice(), requestedMinimum);

        recordChangedPrice(shopId, sku, actorId, PriceType.PURCHASE, oldPurchase, sku.getPurchasePrice());
        recordChangedPrice(shopId, sku, actorId, PriceType.SELLING, oldSelling, sku.getSellingPrice());
        recordChangedPrice(shopId, sku, actorId, PriceType.MINIMUM_SELLING,
                oldMinimum, sku.getMinimumSellingPrice());

        audit(shopId, actorId, "SKU_PRICES_UPDATED", "SKU", skuId, sku.getSkuCode());
        return toSkuView(sku);
    }

    public void archiveSku(UUID actorId, UUID skuId) {
        UUID shopId = activeShop();
        Sku sku = requireSku(shopId, skuId);
        if (sku.getStatus() == CatalogStatus.ARCHIVED) return;
        sku.archive();
        deactivateBarcodes(shopId, skuId);
        audit(shopId, actorId, "SKU_ARCHIVED", "SKU", skuId, sku.getSkuCode());
    }

    public CatalogResponses.BarcodeView addBarcode(
            UUID actorId, UUID skuId, CatalogRequests.AddBarcodeRequest request) {
        UUID shopId = activeShop();
        Sku sku = requireSku(shopId, skuId);
        requireActive(sku.getStatus(), "Barcodes cannot be added to an archived SKU.");
        String normalized = request.barcode().trim().toUpperCase();
        validateBarcodeAvailable(shopId, normalized);

        boolean makePrimary = request.primary()
                || barcodeRepository.findFirstByShopIdAndSkuIdAndPrimaryTrueAndActiveTrue(
                        shopId, skuId).isEmpty();
        if (makePrimary) {
            barcodeRepository.findAllByShopIdAndSkuIdAndActiveTrueOrderByPrimaryDescBarcodeAsc(
                    shopId, skuId).forEach(SkuBarcode::makeSecondary);
            barcodeRepository.flush();
        }
        SkuBarcode barcode = barcodeRepository.save(new SkuBarcode(
                shopId, skuId, normalized, request.barcodeType(), makePrimary));
        audit(shopId, actorId, "SKU_BARCODE_ADDED", "SKU_BARCODE", barcode.getId(), normalized);
        return toBarcodeView(barcode);
    }

    public void deactivateBarcode(UUID actorId, UUID skuId, UUID barcodeId) {
        UUID shopId = activeShop();
        requireSku(shopId, skuId);
        SkuBarcode barcode = barcodeRepository.findByIdAndShopIdAndSkuId(
                barcodeId, shopId, skuId).orElseThrow(() -> new ResourceNotFoundException("Barcode"));
        if (!barcode.isActive()) return;
        boolean wasPrimary = barcode.isPrimary();
        barcode.deactivate();
        if (wasPrimary) {
            barcodeRepository.flush();
            List<SkuBarcode> remaining = barcodeRepository
                    .findAllByShopIdAndSkuIdAndActiveTrueOrderByPrimaryDescBarcodeAsc(shopId, skuId);
            if (!remaining.isEmpty()) remaining.get(0).makePrimary();
        }
        audit(shopId, actorId, "SKU_BARCODE_DEACTIVATED", "SKU_BARCODE",
                barcodeId, barcode.getBarcode());
    }

    @Transactional(readOnly = true)
    public CatalogResponses.SkuView findSkuByBarcode(String barcode) {
        UUID shopId = activeShop();
        String normalized = barcode == null ? "" : barcode.trim().toUpperCase();
        SkuBarcode match = barcodeRepository.findByShopIdAndBarcodeAndActiveTrue(shopId, normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Barcode"));
        Sku sku = requireSku(shopId, match.getSkuId());
        if (sku.getStatus() != CatalogStatus.ACTIVE) {
            throw new ResourceNotFoundException("Barcode");
        }
        return toSkuView(sku);
    }

    public CatalogResponses.UnitConversionView addUnitConversion(
            UUID actorId, UUID skuId, CatalogRequests.AddUnitConversionRequest request) {
        UUID shopId = activeShop();
        Sku sku = requireSku(shopId, skuId);
        requireActive(sku.getStatus(), "Conversions cannot be added to an archived SKU.");
        String unitCode = request.unitCode().trim().toUpperCase();
        if (unitCode.equals(sku.getBaseUnitCode())) {
            throw new ConflictException("The base unit already has a fixed conversion factor of 1.");
        }
        if (conversionRepository.existsByShopIdAndSkuIdAndUnitCodeAndActiveTrue(
                shopId, skuId, unitCode)) {
            throw new ConflictException("An active conversion for this unit already exists.");
        }
        SkuUnitConversion conversion = conversionRepository.save(new SkuUnitConversion(
                shopId, skuId, unitCode, request.toBaseFactor(), false));
        audit(shopId, actorId, "SKU_UNIT_CONVERSION_ADDED", "SKU_UNIT_CONVERSION",
                conversion.getId(), unitCode);
        return toConversionView(conversion, sku.getBaseUnitCode());
    }

    public void deactivateUnitConversion(UUID actorId, UUID skuId, UUID conversionId) {
        UUID shopId = activeShop();
        Sku sku = requireSku(shopId, skuId);
        SkuUnitConversion conversion = conversionRepository
                .findByIdAndShopIdAndSkuIdAndActiveTrue(conversionId, shopId, skuId)
                .orElseThrow(() -> new ResourceNotFoundException("Unit conversion"));
        if (conversion.getUnitCode().equals(sku.getBaseUnitCode())) {
            throw new ConflictException("The base unit conversion cannot be deactivated.");
        }
        if (conversion.isDefaultUnit()) {
            throw new ConflictException("The default selling unit cannot be deactivated.");
        }
        conversion.deactivate();
        audit(shopId, actorId, "SKU_UNIT_CONVERSION_DEACTIVATED",
                "SKU_UNIT_CONVERSION", conversionId, conversion.getUnitCode());
    }

    @Transactional(readOnly = true)
    public List<CatalogResponses.PriceHistoryView> priceHistory(UUID skuId) {
        UUID shopId = activeShop();
        requireSku(shopId, skuId);
        return priceHistoryRepository.findAllByShopIdAndSkuIdOrderByEffectiveAtDesc(shopId, skuId)
                .stream().map(h -> new CatalogResponses.PriceHistoryView(
                        h.getId(), h.getPriceType(), h.getAmount(),
                        h.getChangedByUserId(), h.getEffectiveAt()))
                .toList();
    }

    private UUID activeShop() {
        return shopScopeGuard.requireActiveShopId();
    }

    private ProductCategory requireCategory(UUID shopId, UUID id) {
        return categoryRepository.findByIdAndShopId(id, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Category"));
    }

    private Product requireProduct(UUID shopId, UUID id) {
        return productRepository.findByIdAndShopId(id, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Product"));
    }

    private Sku requireSku(UUID shopId, UUID id) {
        return skuRepository.findByIdAndShopId(id, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("SKU"));
    }

    private void validateCategory(UUID shopId, UUID categoryId) {
        if (categoryId == null) return;
        ProductCategory category = requireCategory(shopId, categoryId);
        requireActive(category.getStatus(), "Products cannot be assigned to an archived category.");
    }

    private void validateBarcodeAvailable(UUID shopId, String barcode) {
        if (barcode == null || barcode.isBlank()) return;
        String normalized = barcode.trim().toUpperCase();
        if (barcodeRepository.existsByShopIdAndBarcodeAndActiveTrue(shopId, normalized)) {
            throw new ConflictException("This barcode is already assigned to another active SKU in this shop.");
        }
    }

    private void recordInitialPrices(Sku sku, UUID actorId) {
        if (sku.getPurchasePrice() != null) {
            priceHistoryRepository.save(new SkuPriceHistory(
                    sku.getShopId(), sku.getId(), PriceType.PURCHASE,
                    sku.getPurchasePrice(), actorId));
        }
        priceHistoryRepository.save(new SkuPriceHistory(
                sku.getShopId(), sku.getId(), PriceType.SELLING,
                sku.getSellingPrice(), actorId));
        if (sku.getMinimumSellingPrice() != null) {
            priceHistoryRepository.save(new SkuPriceHistory(
                    sku.getShopId(), sku.getId(), PriceType.MINIMUM_SELLING,
                    sku.getMinimumSellingPrice(), actorId));
        }
    }

    private void recordChangedPrice(UUID shopId, Sku sku, UUID actorId,
                                    PriceType type, BigDecimal oldValue, BigDecimal newValue) {
        if (!sameAmount(oldValue, newValue) && newValue != null) {
            priceHistoryRepository.save(new SkuPriceHistory(
                    shopId, sku.getId(), type, newValue, actorId));
        }
    }

    private boolean sameAmount(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) return left == right;
        return left.compareTo(right) == 0;
    }

    private void deactivateBarcodes(UUID shopId, UUID skuId) {
        barcodeRepository.findAllByShopIdAndSkuIdAndActiveTrueOrderByPrimaryDescBarcodeAsc(
                shopId, skuId).forEach(SkuBarcode::deactivate);
    }

    private void requireActive(CatalogStatus status, String message) {
        if (status != CatalogStatus.ACTIVE) throw new ConflictException(message);
    }

    private void audit(UUID shopId, UUID actorId, String action,
                       String entityType, UUID entityId, String details) {
        auditService.record(shopId, actorId, action, entityType, entityId, details);
    }

    private boolean canViewCostPrices() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) return false;
        Object principal = authentication.getPrincipal();
        if (!(principal instanceof KiranaPrincipal kiranaPrincipal)) return false;
        return kiranaPrincipal.roles().contains("OWNER")
                || kiranaPrincipal.roles().contains("MANAGER");
    }

    private CatalogResponses.CategoryView toCategoryView(ProductCategory c) {
        return new CatalogResponses.CategoryView(c.getId(), c.getName(),
                c.getDescription(), c.getStatus(), c.getCreatedAt(), c.getUpdatedAt());
    }

    private CatalogResponses.ProductView toProductView(Product p) {
        return new CatalogResponses.ProductView(p.getId(), p.getCategoryId(),
                p.getName(), p.getBrand(), p.getDescription(), p.getImageUrl(),
                p.getStatus(), p.getCreatedAt(), p.getUpdatedAt());
    }

    private CatalogResponses.BarcodeView toBarcodeView(SkuBarcode b) {
        return new CatalogResponses.BarcodeView(b.getId(), b.getBarcode(),
                b.getBarcodeType(), b.isPrimary(), b.isActive(), b.getCreatedAt());
    }

    private CatalogResponses.UnitConversionView toConversionView(
            SkuUnitConversion c, String baseUnitCode) {
        return new CatalogResponses.UnitConversionView(c.getId(), c.getUnitCode(),
                baseUnitCode, c.getToBaseFactor(), c.isDefaultUnit(),
                c.isActive(), c.getCreatedAt());
    }

    private CatalogResponses.SkuView toSkuView(Sku sku) {
        List<CatalogResponses.BarcodeView> barcodes = barcodeRepository
                .findAllByShopIdAndSkuIdAndActiveTrueOrderByPrimaryDescBarcodeAsc(
                        sku.getShopId(), sku.getId())
                .stream().map(this::toBarcodeView).toList();
        List<CatalogResponses.UnitConversionView> conversions = conversionRepository
                .findAllByShopIdAndSkuIdAndActiveTrueOrderByDefaultUnitDescUnitCodeAsc(
                        sku.getShopId(), sku.getId())
                .stream().map(c -> toConversionView(c, sku.getBaseUnitCode())).toList();
        boolean canViewCostPrices = canViewCostPrices();
        return new CatalogResponses.SkuView(
                sku.getId(), sku.getProductId(), sku.getSkuCode(), sku.getDisplayName(),
                sku.getBaseUnitCode(), sku.getDefaultUnitCode(),
                canViewCostPrices ? sku.getPurchasePrice() : null, sku.getSellingPrice(),
                canViewCostPrices ? sku.getMinimumSellingPrice() : null, sku.getHsnCode(), sku.getGstRate(),
                sku.isTaxInclusive(), sku.getStatus(), barcodes, conversions,
                sku.getCreatedAt(), sku.getUpdatedAt()
        );
    }
}
