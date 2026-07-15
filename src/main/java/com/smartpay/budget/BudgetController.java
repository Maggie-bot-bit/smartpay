package com.smartpay.budget;

import com.smartpay.auth.AppUser;
import com.smartpay.security.CurrentUser;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/budgets")
@CrossOrigin(origins = "*")
public class BudgetController {
    private final BudgetRepository budgets;

    public BudgetController(BudgetRepository budgets) {
        this.budgets = budgets;
    }

    @PostMapping
    public Map<String, Object> save(@CurrentUser AppUser user, @RequestBody Map<String, Object> request) {
        String category = String.valueOf(request.getOrDefault("category", "GENERAL")).toUpperCase();
        int month = ((Number) request.getOrDefault("month", 1)).intValue();
        int year = ((Number) request.getOrDefault("year", 2026)).intValue();
        BigDecimal limit = new BigDecimal(String.valueOf(request.getOrDefault("limitAmount", "0")));
        Budget budget = budgets.findByUserAndCategoryIgnoreCaseAndMonthValueAndYearValue(user, category, month, year)
                .orElseGet(Budget::new);
        budget.setUser(user);
        budget.setCategory(category);
        budget.setMonthValue(month);
        budget.setYearValue(year);
        budget.setLimitAmount(limit);
        budget = budgets.save(budget);
        return Map.of("id", budget.getId(), "category", category, "month", month, "year", year, "limitAmount", limit);
    }
}
