package com.smartpay.ml;

import com.smartpay.auth.AppUser;
import com.smartpay.security.CurrentUser;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/ml")
@CrossOrigin(origins = "*")
public class MlController {

    @PostMapping("/predict-category")
    public Map<String, Object> predict(@CurrentUser AppUser user, @RequestBody Map<String, Object> request) {
        String text = (String.valueOf(request.getOrDefault("description", "")) + " "
                + String.valueOf(request.getOrDefault("merchant", ""))).toLowerCase(Locale.ROOT);
        String category = "GENERAL";
        if (text.contains("swiggy") || text.contains("zomato") || text.contains("food")) {
            category = "FOOD";
        } else if (text.contains("uber") || text.contains("ola") || text.contains("fuel")) {
            category = "TRANSPORT";
        } else if (text.contains("amazon") || text.contains("flipkart")) {
            category = "SHOPPING";
        } else if (text.contains("salary")) {
            category = "INCOME";
        }
        BigDecimal confidence = "GENERAL".equals(category) ? new BigDecimal("0.62") : new BigDecimal("0.91");
        return Map.of("category", category, "confidence", confidence, "model", "rules-v1-showcase", "user", user.getEmail());
    }
}
