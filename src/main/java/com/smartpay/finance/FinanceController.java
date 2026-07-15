package com.smartpay.finance;

import com.smartpay.auth.AppUser;
import com.smartpay.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/finance")
@CrossOrigin(origins = "*")
public class FinanceController {
    private final FinanceService financeService;

    public FinanceController(FinanceService financeService) {
        this.financeService = financeService;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@CurrentUser AppUser user) {
        return financeService.dashboard(user);
    }

    @PostMapping("/accounts")
    public Map<String, Object> createAccount(@CurrentUser AppUser user,
                                             @Valid @RequestBody FinanceDtos.CreateAccountRequest request) {
        return financeService.createAccount(user, request);
    }

    @PatchMapping("/accounts/{accountId}/status")
    public Map<String, Object> updateAccountStatus(@CurrentUser AppUser user, @PathVariable Long accountId,
                                                   @Valid @RequestBody FinanceDtos.StatusRequest request) {
        return financeService.updateStatus(user, accountId, request.status());
    }

    @PostMapping("/transactions")
    public Map<String, Object> addTransaction(@CurrentUser AppUser user,
                                              @Valid @RequestBody FinanceDtos.TransactionRequest request) {
        return financeService.addTransaction(user, request);
    }
}
