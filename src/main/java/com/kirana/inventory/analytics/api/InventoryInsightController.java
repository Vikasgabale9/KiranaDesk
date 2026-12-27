package com.kirana.inventory.analytics.api;

import com.kirana.common.response.ApiResponse;
import com.kirana.inventory.analytics.application.InventoryInsightService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/insights")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
public class InventoryInsightController {
    private final InventoryInsightService insights;
    public InventoryInsightController(InventoryInsightService insights) { this.insights = insights; }

    @GetMapping("/summary")
    public ApiResponse<Map<String,Object>> summary(@RequestParam(defaultValue="30") int expiryDays,
            @RequestParam(defaultValue="60") int inactiveDays, HttpServletRequest request) {
        return ApiResponse.success("Inventory insight summary retrieved.", insights.summary(expiryDays,inactiveDays), request.getRequestURI());
    }

    @GetMapping("/low-stock")
    public ApiResponse<List<Map<String,Object>>> lowStock(HttpServletRequest request) {
        return ApiResponse.success("Low-stock alerts retrieved.", insights.lowStock(), request.getRequestURI());
    }

    @GetMapping("/expiry")
    public ApiResponse<List<Map<String,Object>>> expiry(@RequestParam(defaultValue="30") int days, HttpServletRequest request) {
        return ApiResponse.success("Expiry alerts retrieved.", insights.expiryAlerts(days), request.getRequestURI());
    }

    @GetMapping("/slow-moving")
    public ApiResponse<List<Map<String,Object>>> slowMoving(@RequestParam(defaultValue="60") int inactiveDays, HttpServletRequest request) {
        return ApiResponse.success("Slow-moving inventory retrieved.", insights.slowMoving(inactiveDays), request.getRequestURI());
    }

    @PutMapping("/sku/{skuId}/reorder-level")
    public ApiResponse<Map<String,Object>> setReorderLevel(@PathVariable UUID skuId,
            @Valid @RequestBody InventoryInsightRequests.ReorderLevelRequest body, HttpServletRequest request) {
        return ApiResponse.success("SKU reorder level saved.", insights.setReorderLevel(skuId,body.reorderLevel()), request.getRequestURI());
    }
}
