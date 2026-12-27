package com.kirana.procurement.api;

import com.kirana.common.response.ApiResponse;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.procurement.application.ProcurementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/procurement")
public class ProcurementController {
    private final ProcurementService service;

    public ProcurementController(ProcurementService service) {
        this.service = service;
    }

    @GetMapping("/suppliers")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<List<ProcurementResponses.SupplierView>> suppliers(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            HttpServletRequest request) {
        return ApiResponse.success("Suppliers retrieved successfully.",
                service.listSuppliers(q, includeArchived), request.getRequestURI());
    }

    @PostMapping("/suppliers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.SupplierView> createSupplier(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @Valid @RequestBody ProcurementRequests.SupplierRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Supplier created successfully.",
                service.createSupplier(principal.userId(), body), request.getRequestURI());
    }

    @GetMapping("/suppliers/{supplierId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<ProcurementResponses.SupplierView> getSupplier(
            @PathVariable UUID supplierId, HttpServletRequest request) {
        return ApiResponse.success("Supplier retrieved successfully.",
                service.getSupplier(supplierId), request.getRequestURI());
    }

    @PutMapping("/suppliers/{supplierId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.SupplierView> updateSupplier(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID supplierId,
            @Valid @RequestBody ProcurementRequests.SupplierRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Supplier updated successfully.",
                service.updateSupplier(principal.userId(), supplierId, body), request.getRequestURI());
    }

    @DeleteMapping("/suppliers/{supplierId}")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<Void> archiveSupplier(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID supplierId,
            HttpServletRequest request) {
        service.archiveSupplier(principal.userId(), supplierId);
        return ApiResponse.success("Supplier archived successfully.", request.getRequestURI());
    }

    @GetMapping("/purchase-orders")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<ProcurementResponses.PurchaseOrderView>> purchaseOrders(
            @RequestParam(required = false) UUID supplierId, HttpServletRequest request) {
        return ApiResponse.success("Purchase orders retrieved successfully.",
                service.listPurchaseOrders(supplierId), request.getRequestURI());
    }

    @PostMapping("/purchase-orders")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.PurchaseOrderView> createPurchaseOrder(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @Valid @RequestBody ProcurementRequests.CreatePurchaseOrderRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Purchase order created as draft.",
                service.createPurchaseOrder(principal.userId(), body), request.getRequestURI());
    }

    @GetMapping("/purchase-orders/{orderId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.PurchaseOrderView> getPurchaseOrder(
            @PathVariable UUID orderId, HttpServletRequest request) {
        return ApiResponse.success("Purchase order retrieved successfully.",
                service.getPurchaseOrder(orderId), request.getRequestURI());
    }

    @PostMapping("/purchase-orders/{orderId}/place")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.PurchaseOrderView> placePurchaseOrder(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID orderId, HttpServletRequest request) {
        return ApiResponse.success("Purchase order placed successfully.",
                service.placePurchaseOrder(principal.userId(), orderId), request.getRequestURI());
    }

    @PostMapping("/purchase-orders/{orderId}/cancel")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.PurchaseOrderView> cancelPurchaseOrder(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID orderId, HttpServletRequest request) {
        return ApiResponse.success("Purchase order cancelled.",
                service.cancelPurchaseOrder(principal.userId(), orderId), request.getRequestURI());
    }

    @PostMapping("/purchase-orders/{orderId}/receipts")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.GoodsReceiptView> receiveGoods(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody ProcurementRequests.CreateGoodsReceiptRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Goods receipt recorded. Inventory posting will be handled by the inventory module.",
                service.receiveGoods(principal.userId(), orderId, body), request.getRequestURI());
    }

    @GetMapping("/purchase-orders/{orderId}/receipts")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<ProcurementResponses.GoodsReceiptView>> receipts(
            @PathVariable UUID orderId, HttpServletRequest request) {
        return ApiResponse.success("Goods receipts retrieved successfully.",
                service.listGoodsReceipts(orderId), request.getRequestURI());
    }

    @GetMapping("/purchase-invoices")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<ProcurementResponses.PurchaseInvoiceView>> invoices(
            @RequestParam(required = false) UUID supplierId, HttpServletRequest request) {
        return ApiResponse.success("Purchase invoices retrieved successfully.",
                service.listPurchaseInvoices(supplierId), request.getRequestURI());
    }

    @PostMapping("/purchase-invoices")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.PurchaseInvoiceView> createInvoice(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @Valid @RequestBody ProcurementRequests.CreatePurchaseInvoiceRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Purchase invoice recorded successfully.",
                service.createPurchaseInvoice(principal.userId(), body), request.getRequestURI());
    }

    @GetMapping("/purchase-invoices/{invoiceId}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.PurchaseInvoiceView> getInvoice(
            @PathVariable UUID invoiceId, HttpServletRequest request) {
        return ApiResponse.success("Purchase invoice retrieved successfully.",
                service.getPurchaseInvoice(invoiceId), request.getRequestURI());
    }

    @PostMapping("/purchase-invoices/{invoiceId}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.PurchaseReturnView> recordPurchaseReturn(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID invoiceId,
            @Valid @RequestBody ProcurementRequests.CreatePurchaseReturnRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Purchase return recorded. Inventory reduction will be handled by the inventory module.",
                service.recordPurchaseReturn(principal.userId(), invoiceId, body), request.getRequestURI());
    }

    @GetMapping("/purchase-invoices/{invoiceId}/returns")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<ProcurementResponses.PurchaseReturnView>> purchaseReturns(
            @PathVariable UUID invoiceId, HttpServletRequest request) {
        return ApiResponse.success("Purchase returns retrieved successfully.",
                service.listPurchaseReturns(invoiceId), request.getRequestURI());
    }

    @PostMapping("/suppliers/{supplierId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.SupplierPaymentView> recordPayment(
            @AuthenticationPrincipal KiranaPrincipal principal,
            @PathVariable UUID supplierId,
            @Valid @RequestBody ProcurementRequests.SupplierPaymentRequest body,
            HttpServletRequest request) {
        return ApiResponse.success("Supplier payment recorded successfully.",
                service.recordSupplierPayment(principal.userId(), supplierId, body), request.getRequestURI());
    }

    @GetMapping("/suppliers/{supplierId}/payments")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<ProcurementResponses.SupplierPaymentView>> payments(
            @PathVariable UUID supplierId, HttpServletRequest request) {
        return ApiResponse.success("Supplier payments retrieved successfully.",
                service.listSupplierPayments(supplierId), request.getRequestURI());
    }

    @GetMapping("/suppliers/{supplierId}/balance")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProcurementResponses.SupplierBalanceView> supplierBalance(
            @PathVariable UUID supplierId, HttpServletRequest request) {
        return ApiResponse.success("Supplier balance retrieved successfully.",
                service.supplierBalance(supplierId), request.getRequestURI());
    }

    @GetMapping("/price-comparison")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<ProcurementResponses.SupplierPriceComparisonView>> comparePrices(
            @RequestParam UUID skuId, HttpServletRequest request) {
        return ApiResponse.success("Supplier landed-cost comparison retrieved successfully.",
                service.compareSupplierPrices(skuId), request.getRequestURI());
    }
}
