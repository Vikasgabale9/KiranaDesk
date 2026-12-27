package com.kirana.analytics.api;

import com.kirana.analytics.application.FinancialReportService;
import com.kirana.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
public class FinancialReportController {
    private final FinancialReportService reports;
    public FinancialReportController(FinancialReportService reports) { this.reports=reports; }

    @GetMapping("/dashboard")
    public ApiResponse<Map<String,Object>> dashboard(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,HttpServletRequest request) {
        validate(from,to); return ApiResponse.success("Financial dashboard retrieved.",reports.dashboard(from,to),request.getRequestURI());
    }
    @GetMapping("/profit-and-loss")
    public ApiResponse<Map<String,Object>> profitAndLoss(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,HttpServletRequest request) {
        validate(from,to); return ApiResponse.success("Profit and loss report retrieved.",reports.profitAndLoss(from,to),request.getRequestURI());
    }
    @GetMapping("/sales-daily")
    public ApiResponse<List<Map<String,Object>>> daily(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,HttpServletRequest request) {
        validate(from,to); return ApiResponse.success("Daily sales and expense trend retrieved.",reports.dailyTrend(from,to),request.getRequestURI());
    }
    @GetMapping("/top-products")
    public ApiResponse<List<Map<String,Object>>> topProducts(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue="10") int limit,HttpServletRequest request) {
        validate(from,to); if(limit<1||limit>100) throw new IllegalArgumentException("limit must be between 1 and 100");
        return ApiResponse.success("Top products report retrieved.",reports.topProducts(from,to,limit),request.getRequestURI());
    }
    @GetMapping("/expense-breakdown")
    public ApiResponse<List<Map<String,Object>>> expenseBreakdown(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,HttpServletRequest request) {
        validate(from,to); return ApiResponse.success("Expense breakdown retrieved.",reports.expenseBreakdown(from,to),request.getRequestURI());
    }
    private void validate(LocalDate from,LocalDate to) {
        if(from==null||to==null||to.isBefore(from)) throw new IllegalArgumentException("A valid date range is required");
        if(to.isAfter(LocalDate.now().plusDays(1))) throw new IllegalArgumentException("Report end date cannot be in the future");
        if(from.isBefore(to.minusYears(5))) throw new IllegalArgumentException("Report range cannot exceed five years");
    }
}
