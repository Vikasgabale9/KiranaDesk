package com.kirana.catalog.api;

import com.kirana.catalog.application.CatalogService;
import com.kirana.common.response.ApiResponse;
import com.kirana.common.exception.ApplicationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import com.kirana.common.security.KiranaPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog")
public class CatalogController {
    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/categories")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<Page<CatalogResponses.CategoryView>> listCategories(
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest request) {
        return ApiResponse.success("Categories retrieved successfully.",
                catalogService.listCategories(includeArchived,
                        pageRequest(page, size, Sort.by(Sort.Direction.ASC, "name"))),
                request.getRequestURI());
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.CategoryView> createCategory(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @Valid @RequestBody CatalogRequests.CategoryRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Category created successfully.",
                catalogService.createCategory(principal.userId(), body),
                request.getRequestURI());
    }

    @PutMapping("/categories/{categoryId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.CategoryView> updateCategory(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID categoryId,
            @Valid @RequestBody CatalogRequests.CategoryRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Category updated successfully.",
                catalogService.updateCategory(principal.userId(), categoryId, body),
                request.getRequestURI());
    }

    @DeleteMapping("/categories/{categoryId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Void> archiveCategory(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID categoryId,
            HttpServletRequest request) {
        catalogService.archiveCategory(principal.userId(), categoryId);
        return ApiResponse.success("Category archived successfully.", request.getRequestURI());
    }

    @GetMapping("/products")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<Page<CatalogResponses.ProductView>> listProducts(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest request) {
        return ApiResponse.success("Products retrieved successfully.",
                catalogService.listProducts(categoryId, includeArchived, q,
                        pageRequest(page, size, Sort.by(Sort.Direction.ASC, "name"))),
                request.getRequestURI());
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.ProductView> createProduct(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @Valid @RequestBody CatalogRequests.ProductRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Product created successfully.",
                catalogService.createProduct(principal.userId(), body),
                request.getRequestURI());
    }

    @GetMapping("/products/{productId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<CatalogResponses.ProductView> getProduct(
            @PathVariable UUID productId, HttpServletRequest request) {
        return ApiResponse.success("Product retrieved successfully.",
                catalogService.getProduct(productId), request.getRequestURI());
    }

    @PutMapping("/products/{productId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.ProductView> updateProduct(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID productId,
            @Valid @RequestBody CatalogRequests.ProductRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Product updated successfully.",
                catalogService.updateProduct(principal.userId(), productId, body),
                request.getRequestURI());
    }

    @DeleteMapping("/products/{productId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Void> archiveProduct(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID productId,
            HttpServletRequest request) {
        catalogService.archiveProduct(principal.userId(), productId);
        return ApiResponse.success("Product and its active SKUs archived successfully.",
                request.getRequestURI());
    }

    @GetMapping("/products/{productId}/skus")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<Page<CatalogResponses.SkuView>> listSkus(
            @PathVariable UUID productId,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest request) {
        return ApiResponse.success("SKUs retrieved successfully.",
                catalogService.listSkus(productId, includeArchived,
                        pageRequest(page, size, Sort.by(Sort.Direction.ASC, "skuCode"))),
                request.getRequestURI());
    }

    @PostMapping("/products/{productId}/skus")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.SkuView> createSku(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID productId,
            @Valid @RequestBody CatalogRequests.CreateSkuRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("SKU created successfully.",
                catalogService.createSku(principal.userId(), productId, body),
                request.getRequestURI());
    }

    @GetMapping("/skus/{skuId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<CatalogResponses.SkuView> getSku(
            @PathVariable UUID skuId, HttpServletRequest request) {
        return ApiResponse.success("SKU retrieved successfully.",
                catalogService.getSku(skuId), request.getRequestURI());
    }

    @PutMapping("/skus/{skuId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.SkuView> updateSkuDetails(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID skuId,
            @Valid @RequestBody CatalogRequests.UpdateSkuDetailsRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("SKU details updated successfully.",
                catalogService.updateSkuDetails(principal.userId(), skuId, body),
                request.getRequestURI());
    }

    @PatchMapping("/skus/{skuId}/prices")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.SkuView> updatePrices(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID skuId,
            @Valid @RequestBody CatalogRequests.UpdatePricesRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("SKU prices updated successfully.",
                catalogService.updatePrices(principal.userId(), skuId, body),
                request.getRequestURI());
    }

    @DeleteMapping("/skus/{skuId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Void> archiveSku(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID skuId,
            HttpServletRequest request) {
        catalogService.archiveSku(principal.userId(), skuId);
        return ApiResponse.success("SKU archived successfully.", request.getRequestURI());
    }

    @PostMapping("/skus/{skuId}/barcodes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.BarcodeView> addBarcode(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID skuId,
            @Valid @RequestBody CatalogRequests.AddBarcodeRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Barcode assigned successfully.",
                catalogService.addBarcode(principal.userId(), skuId, body),
                request.getRequestURI());
    }

    @DeleteMapping("/skus/{skuId}/barcodes/{barcodeId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Void> deactivateBarcode(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID skuId,
            @PathVariable UUID barcodeId,
            HttpServletRequest request) {
        catalogService.deactivateBarcode(principal.userId(), skuId, barcodeId);
        return ApiResponse.success("Barcode deactivated successfully.", request.getRequestURI());
    }

    @GetMapping("/barcodes/lookup")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<CatalogResponses.SkuView> lookupBarcode(
            @RequestParam String value, HttpServletRequest request) {
        return ApiResponse.success("Barcode matched successfully.",
                catalogService.findSkuByBarcode(value), request.getRequestURI());
    }

    @PostMapping("/skus/{skuId}/unit-conversions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CatalogResponses.UnitConversionView> addUnitConversion(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID skuId,
            @Valid @RequestBody CatalogRequests.AddUnitConversionRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Unit conversion added successfully.",
                catalogService.addUnitConversion(principal.userId(), skuId, body),
                request.getRequestURI());
    }

    @DeleteMapping("/skus/{skuId}/unit-conversions/{conversionId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Void> deactivateUnitConversion(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID skuId,
            @PathVariable UUID conversionId,
            HttpServletRequest request) {
        catalogService.deactivateUnitConversion(principal.userId(), skuId, conversionId);
        return ApiResponse.success("Unit conversion deactivated successfully.",
                request.getRequestURI());
    }

    @GetMapping("/skus/{skuId}/price-history")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<CatalogResponses.PriceHistoryView>> priceHistory(
            @PathVariable UUID skuId, HttpServletRequest request) {
        return ApiResponse.success("SKU price history retrieved successfully.",
                catalogService.priceHistory(skuId), request.getRequestURI());
    }

    private Pageable pageRequest(int page, int size, Sort sort) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApplicationException(
                    "INVALID_PAGE_REQUEST",
                    "Page must be zero or greater and size must be between 1 and 100.",
                    HttpStatus.BAD_REQUEST
            );
        }
        return PageRequest.of(page, size, sort);
    }
}
