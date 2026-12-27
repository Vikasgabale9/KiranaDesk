package com.kirana.sales.api;

import com.kirana.common.response.ApiResponse;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.sales.application.SalesService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sales")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','STAFF')")
public class SalesController {
    private final SalesService service;
    public SalesController(SalesService service) { this.service=service; }

    @PostMapping("/invoices")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SalesResponses.Invoice> create(@AuthenticationPrincipal KiranaPrincipal actor,
        @Valid @RequestBody SalesRequests.CreateSaleRequest body,HttpServletRequest req) {
        return ApiResponse.success("Sales invoice completed.",service.create(actor.userId(),body),req.getRequestURI());
    }

    @GetMapping("/invoices")
    public ApiResponse<List<SalesResponses.Invoice>> list(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,HttpServletRequest req) {
        return ApiResponse.success("Sales invoices retrieved.",service.list(from,to),req.getRequestURI());
    }

    @GetMapping("/invoices/{invoiceId}")
    public ApiResponse<SalesResponses.Invoice> get(@PathVariable UUID invoiceId,HttpServletRequest req) {
        return ApiResponse.success("Sales invoice retrieved.",service.getInvoice(invoiceId),req.getRequestURI());
    }

    @PostMapping("/invoices/{invoiceId}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SalesResponses.SalesReturn> createReturn(@AuthenticationPrincipal KiranaPrincipal actor,
        @PathVariable UUID invoiceId,@Valid @RequestBody SalesRequests.CreateReturnRequest body,HttpServletRequest req) {
        return ApiResponse.success("Sales return recorded; accepted items restored to stock as store credit.",
            service.createReturn(actor.userId(),invoiceId,body),req.getRequestURI());
    }
}
