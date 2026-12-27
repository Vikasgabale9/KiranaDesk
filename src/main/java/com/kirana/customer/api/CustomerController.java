package com.kirana.customer.api;

import com.kirana.common.response.ApiResponse;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.customer.application.CustomerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
public class CustomerController {
    private final CustomerService service;
    public CustomerController(CustomerService service) { this.service=service; }

    @GetMapping
    public ApiResponse<List<CustomerResponses.CustomerView>> list(
        @RequestParam(required=false) String q,@RequestParam(defaultValue="false") boolean includeArchived,
        HttpServletRequest req) {
        return ApiResponse.success("Customers retrieved.",service.list(q,includeArchived),req.getRequestURI());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CustomerResponses.CustomerView> create(@AuthenticationPrincipal KiranaPrincipal actor,
        @Valid @RequestBody CustomerRequests.CustomerRequest body,HttpServletRequest req) {
        return ApiResponse.success("Customer created.",service.create(actor.userId(),body),req.getRequestURI());
    }

    @GetMapping("/{customerId}")
    public ApiResponse<CustomerResponses.CustomerView> get(@PathVariable UUID customerId,HttpServletRequest req) {
        return ApiResponse.success("Customer retrieved.",service.get(customerId),req.getRequestURI());
    }

    @PutMapping("/{customerId}")
    public ApiResponse<CustomerResponses.CustomerView> update(@AuthenticationPrincipal KiranaPrincipal actor,
        @PathVariable UUID customerId,@Valid @RequestBody CustomerRequests.CustomerRequest body,HttpServletRequest req) {
        return ApiResponse.success("Customer updated.",service.update(actor.userId(),customerId,body),req.getRequestURI());
    }

    @DeleteMapping("/{customerId}")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<Void> archive(@AuthenticationPrincipal KiranaPrincipal actor,@PathVariable UUID customerId,
        HttpServletRequest req) {
        service.archive(actor.userId(),customerId);
        return ApiResponse.success("Customer archived.",req.getRequestURI());
    }

    @PostMapping("/{customerId}/charges")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CustomerResponses.ChargeView> charge(@AuthenticationPrincipal KiranaPrincipal actor,
        @PathVariable UUID customerId,@Valid @RequestBody CustomerRequests.ChargeRequest body,HttpServletRequest req) {
        return ApiResponse.success("Customer credit charge recorded.",service.charge(actor.userId(),customerId,body),req.getRequestURI());
    }

    @PostMapping("/{customerId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CustomerResponses.PaymentView> payment(@AuthenticationPrincipal KiranaPrincipal actor,
        @PathVariable UUID customerId,@Valid @RequestBody CustomerRequests.PaymentRequest body,HttpServletRequest req) {
        return ApiResponse.success("Customer payment received.",service.payment(actor.userId(),customerId,body),req.getRequestURI());
    }

    @GetMapping("/{customerId}/balance")
    public ApiResponse<CustomerResponses.CustomerBalance> balance(@PathVariable UUID customerId,HttpServletRequest req) {
        return ApiResponse.success("Customer balance retrieved.",service.balance(customerId),req.getRequestURI());
    }

    @GetMapping("/{customerId}/charges")
    public ApiResponse<List<CustomerResponses.ChargeView>> charges(@PathVariable UUID customerId,HttpServletRequest req) {
        return ApiResponse.success("Customer credit transactions retrieved.",service.charges(customerId),req.getRequestURI());
    }

    @GetMapping("/{customerId}/payments")
    public ApiResponse<List<CustomerResponses.PaymentView>> payments(@PathVariable UUID customerId,HttpServletRequest req) {
        return ApiResponse.success("Customer payments retrieved.",service.payments(customerId),req.getRequestURI());
    }

    @GetMapping("/{customerId}/ledger")
    public ApiResponse<List<CustomerResponses.LedgerEntry>> ledger(@PathVariable UUID customerId,HttpServletRequest req) {
        return ApiResponse.success("Customer ledger retrieved.",service.ledger(customerId),req.getRequestURI());
    }
}
