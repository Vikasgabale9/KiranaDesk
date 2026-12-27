package com.kirana.expense.api;
import com.kirana.common.response.ApiResponse; import com.kirana.common.security.KiranaPrincipal; import com.kirana.expense.application.ExpenseService;
import jakarta.servlet.http.HttpServletRequest; import jakarta.validation.Valid; import org.springframework.http.HttpStatus; import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal; import org.springframework.web.bind.annotation.*; import java.util.*;
@RestController @RequestMapping("/api/v1/expenses") @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
public class ExpenseController {
 private final ExpenseService service; public ExpenseController(ExpenseService service){this.service=service;}
 @GetMapping("/categories") public ApiResponse<List<ExpenseResponses.Category>> categories(HttpServletRequest r){return ApiResponse.success("Expense categories retrieved.",service.categories(),r.getRequestURI());}
 @PostMapping("/categories") @ResponseStatus(HttpStatus.CREATED) public ApiResponse<ExpenseResponses.Category> category(@AuthenticationPrincipal KiranaPrincipal a,@Valid @RequestBody ExpenseRequests.CategoryRequest b,HttpServletRequest r){return ApiResponse.success("Expense category created.",service.createCategory(a.userId(),b),r.getRequestURI());}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) public ApiResponse<ExpenseResponses.Expense> create(@AuthenticationPrincipal KiranaPrincipal a,@Valid @RequestBody ExpenseRequests.ExpenseRequest b,HttpServletRequest r){return ApiResponse.success("Expense recorded.",service.create(a.userId(),b),r.getRequestURI());}
 @GetMapping public ApiResponse<List<ExpenseResponses.Expense>> list(@RequestParam(required=false) java.time.LocalDate from,@RequestParam(required=false) java.time.LocalDate to,HttpServletRequest r){return ApiResponse.success("Expenses retrieved.",service.list(from,to),r.getRequestURI());}
 @GetMapping("/{id}") public ApiResponse<ExpenseResponses.Expense> get(@PathVariable UUID id,HttpServletRequest r){return ApiResponse.success("Expense retrieved.",service.get(id),r.getRequestURI());}
 @PostMapping("/{id}/payments") @ResponseStatus(HttpStatus.CREATED) public ApiResponse<ExpenseResponses.Payment> pay(@AuthenticationPrincipal KiranaPrincipal a,@PathVariable UUID id,@Valid @RequestBody ExpenseRequests.PaymentRequest b,HttpServletRequest r){return ApiResponse.success("Expense payment recorded and cashbook updated.",service.pay(a.userId(),id,b),r.getRequestURI());}
}
