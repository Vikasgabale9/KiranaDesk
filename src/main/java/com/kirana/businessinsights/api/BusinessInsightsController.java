package com.kirana.businessinsights.api;

import com.kirana.businessinsights.application.BusinessInsightsService;
import com.kirana.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/business-insights")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
public class BusinessInsightsController {
    private final BusinessInsightsService insights;

    public BusinessInsightsController(BusinessInsightsService insights) { this.insights = insights; }

    @GetMapping("/customers")
    public ApiResponse<List<Map<String,Object>>> customers(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue="20") int limit, HttpServletRequest request) {
        return ApiResponse.success("Customer purchase insights retrieved.", insights.customerInsights(from,to,limit), request.getRequestURI());
    }

    @GetMapping("/suppliers")
    public ApiResponse<List<Map<String,Object>>> suppliers(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue="20") int limit, HttpServletRequest request) {
        return ApiResponse.success("Supplier performance retrieved.", insights.supplierPerformance(from,to,limit), request.getRequestURI());
    }

    @GetMapping("/purchase-plan")
    public ApiResponse<List<Map<String,Object>>> purchasePlan(
            @RequestParam(defaultValue="30") int salesLookbackDays,
            @RequestParam(defaultValue="14") int targetCoverageDays,
            @RequestParam(defaultValue="100") int limit, HttpServletRequest request) {
        return ApiResponse.success("Purchase recommendations retrieved.",
                insights.purchasePlan(salesLookbackDays,targetCoverageDays,limit), request.getRequestURI());
    }
}
