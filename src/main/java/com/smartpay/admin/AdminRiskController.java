package com.smartpay.admin;

import com.smartpay.auth.AppUser;
import com.smartpay.finance.FinanceService;
import com.smartpay.payment.TransferService;
import com.smartpay.security.CurrentUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/risk")
@CrossOrigin(origins = "*")
public class AdminRiskController {
    private final TransferService transferService;
    private final FinanceService financeService;

    public AdminRiskController(TransferService transferService, FinanceService financeService) {
        this.transferService = transferService;
        this.financeService = financeService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> dashboard() {
        return Map.of(
                "flaggedCount", transferService.pendingCount(),
                "pendingCount", transferService.pendingCount(),
                "failedCount", transferService.failedCount(),
                "recentFlaggedTransfers", transferService.pending().get("transfers")
        );
    }

    @PatchMapping("/accounts/{accountId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> updateAccount(@CurrentUser AppUser user, @PathVariable Long accountId,
                                             @RequestBody Map<String, String> request) {
        return financeService.updateStatus(user, accountId,
                request.getOrDefault("status", "ACTIVE"));
    }
}
