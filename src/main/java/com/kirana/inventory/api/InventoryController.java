package com.kirana.inventory.api;

import com.kirana.common.response.ApiResponse;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.inventory.application.InventoryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {
    private final InventoryService service;
    public InventoryController(InventoryService service) { this.service=service; }

    @PostMapping("/opening-stock")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<InventoryResponses.Balance> opening(@AuthenticationPrincipal KiranaPrincipal actor,
        @Valid @RequestBody InventoryRequests.OpeningStockRequest body,HttpServletRequest req) {
        return ApiResponse.success("Opening stock recorded.",service.opening(actor.userId(),body),req.getRequestURI());
    }

    @PostMapping("/adjustments")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<InventoryResponses.Balance> adjust(@AuthenticationPrincipal KiranaPrincipal actor,
        @Valid @RequestBody InventoryRequests.AdjustmentRequest body,HttpServletRequest req) {
        return ApiResponse.success("Stock adjustment recorded.",service.adjust(actor.userId(),body),req.getRequestURI());
    }

    @PostMapping("/receipts/post")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Map<String,Object>> postReceipt(@AuthenticationPrincipal KiranaPrincipal actor,
        @Valid @RequestBody InventoryRequests.ReceiptPostingRequest body,HttpServletRequest req) {
        return ApiResponse.success("Accepted delivery posted to inventory.",service.postReceipt(actor.userId(),body),req.getRequestURI());
    }

    @PostMapping("/purchase-returns/post")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Map<String,Object>> postReturn(@AuthenticationPrincipal KiranaPrincipal actor,
        @Valid @RequestBody InventoryRequests.ReturnPostingRequest body,HttpServletRequest req) {
        return ApiResponse.success("Supplier return dispatched and stock reduced.",service.postPurchaseReturn(actor.userId(),body),req.getRequestURI());
    }

    @GetMapping("/receipts/{receiptId}/posting-status")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Map<String,Object>> receiptPostingStatus(@PathVariable UUID receiptId,HttpServletRequest req) {
        return ApiResponse.success("Goods receipt posting status retrieved.",service.receiptPostingStatus(receiptId),req.getRequestURI());
    }

    @GetMapping("/purchase-returns/{returnId}/posting-status")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<Map<String,Object>> returnPostingStatus(@PathVariable UUID returnId,HttpServletRequest req) {
        return ApiResponse.success("Supplier return posting status retrieved.",service.supplierReturnPostingStatus(returnId),req.getRequestURI());
    }

    @GetMapping("/balances")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<List<InventoryResponses.Balance>> balances(HttpServletRequest req) {
        return ApiResponse.success("Inventory balances retrieved.",service.balances(),req.getRequestURI());
    }

    @GetMapping("/skus/{skuId}/batches")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<List<InventoryResponses.Batch>> batches(@PathVariable UUID skuId,HttpServletRequest req) {
        return ApiResponse.success("Available batches retrieved in expiry-first order.",service.batches(skuId),req.getRequestURI());
    }

    @GetMapping("/movements")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
    public ApiResponse<List<InventoryResponses.Movement>> movements(@RequestParam(required=false) UUID skuId,HttpServletRequest req) {
        return ApiResponse.success("Stock movement history retrieved.",service.movements(skuId),req.getRequestURI());
    }

    @GetMapping("/reconciliation")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<InventoryResponses.Reconciliation>> reconciliation(HttpServletRequest req) {
        return ApiResponse.success("Inventory quantity reconciliation completed.",service.reconcile(),req.getRequestURI());
    }
}
