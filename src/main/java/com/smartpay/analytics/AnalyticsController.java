package com.smartpay.analytics;

import com.smartpay.auth.AppUser;
import com.smartpay.finance.FinanceService;
import com.smartpay.payment.TransferService;
import com.smartpay.security.CurrentUser;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
public class AnalyticsController {
    private final FinanceService financeService;
    private final TransferService transferService;

    public AnalyticsController(FinanceService financeService, TransferService transferService) {
        this.financeService = financeService;
        this.transferService = transferService;
    }

    @GetMapping("/api/analytics/dashboard")
    public Map<String, Object> dashboard(@CurrentUser AppUser user) {
        Map<String, Object> summary = financeService.monthlySummary(user);
        List<Map<String, Object>> categories = financeService.categoryBreakdown(user);
        String topCategory = categories.isEmpty() ? "" : String.valueOf(categories.get(0).get("category"));
        return Map.of(
                "summary", summary,
                "monthlyTrend", List.of(
                        Map.of("period", "Current", "income", summary.get("totalIncome"), "expense", summary.get("totalExpense"), "net", summary.get("netCashflow"))
                ),
                "categoryBreakdown", categories,
                "topMerchants", List.of(
                        Map.of("merchant", "UPI Transfer", "amount", new BigDecimal("1200")),
                        Map.of("merchant", "Razorpay", "amount", new BigDecimal("900"))
                ),
                "recurringExpenses", List.of(),
                "operationalSignals", Map.of(
                        "topSpendCategory", topCategory,
                        "recurringExpenseCount", 0,
                        "pendingTransfers", transferService.pendingCount()
                )
        );
    }

    @GetMapping("/api/insights/monthly")
    public Map<String, Object> insight(@CurrentUser AppUser user) {
        Map<String, Object> summary = financeService.monthlySummary(user);
        List<Map<String, Object>> categories = financeService.categoryBreakdown(user);
        String message = "You are tracking " + categories.size()
                + " spending categories. Keep high-value transfers behind manual review and use budgets for repeat expenses.";
        return Map.of(
                "insight", message,
                "summary", summary,
                "topCategories", categories,
                "recurringExpenses", List.of(),
                "operationalSignals", Map.of("pendingReviews", transferService.pendingCount())
        );
    }
}
