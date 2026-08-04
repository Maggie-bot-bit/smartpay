package com.smartpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartpay.support.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Coverage for the supporting product features: budgets, analytics,
 * category prediction, KYC edge cases, and the mock Razorpay checkout.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:smartpay_platform_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.rate-limit.enabled=false",
        "OUTBOX_PUBLISH_DELAY_MS=60000"
})
class PlatformFeaturesTest extends ApiTestBase {

    @Test
    void budgetsAreUpsertedNotDuplicated() throws Exception {
        String token = registerAndToken(uniqueEmail("budgeter"));

        JsonNode first = postJson("/api/budgets", token, Map.of(
                "category", "food", "month", 3, "year", 2026, "limitAmount", "8000"));
        JsonNode second = postJson("/api/budgets", token, Map.of(
                "category", "FOOD", "month", 3, "year", 2026, "limitAmount", "9500"));

        assertThat(second.get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(new BigDecimal(second.get("limitAmount").asText())).isEqualByComparingTo("9500");
        assertThat(second.get("category").asText()).isEqualTo("FOOD");
    }

    @Test
    void analyticsReflectRecordedTransactions() throws Exception {
        String token = registerAndToken(uniqueEmail("analyst"));
        long accountId = firstAccountId(token);

        postJson("/api/finance/transactions", token, Map.of(
                "accountId", accountId, "type", "DEBIT", "amount", "1250.00", "category", "FOOD"));

        JsonNode dashboard = getJson("/api/analytics/dashboard", token);
        BigDecimal expense = new BigDecimal(dashboard.get("summary").get("totalExpense").asText());
        assertThat(expense).isGreaterThanOrEqualTo(new BigDecimal("1250.00"));
        assertThat(dashboard.get("categoryBreakdown").toString()).contains("FOOD");

        JsonNode insight = getJson("/api/insights/monthly", token);
        assertThat(insight.get("insight").asText()).isNotBlank();
    }

    @Test
    void categoryPredictionUsesKeywordRules() throws Exception {
        String token = registerAndToken(uniqueEmail("predictor"));

        JsonNode food = postJson("/api/ml/predict-category", token,
                Map.of("description", "Swiggy dinner order"));
        assertThat(food.get("category").asText()).isEqualTo("FOOD");

        JsonNode transport = postJson("/api/ml/predict-category", token,
                Map.of("description", "Uber ride home", "merchant", "Uber"));
        assertThat(transport.get("category").asText()).isEqualTo("TRANSPORT");

        JsonNode fallback = postJson("/api/ml/predict-category", token,
                Map.of("description", "Miscellaneous stuff"));
        assertThat(fallback.get("category").asText()).isEqualTo("GENERAL");
    }

    @Test
    void kycOtpCannotBeVerifiedBeforeSubmitting() throws Exception {
        String token = registerAndToken(uniqueEmail("kyc-early"));

        postRequest("/api/kyc/verify-otp", token, Map.of("otp", "123456"))
                .andExpect(status().isConflict());
    }

    @Test
    void mockRazorpayCheckoutCreatesAndVerifiesOrders() throws Exception {
        JsonNode order = postJson("/api/payments/create-order", null, Map.of(
                "amount", 49900, "currency", "INR", "receipt", "rcpt_test"));
        assertThat(order.get("id").asText()).startsWith("order_demo_");
        assertThat(order.get("status").asText()).isEqualTo("created");

        postRequest("/api/payments/verify", null, Map.of(
                "razorpayOrderId", order.get("id").asText(),
                "razorpayPaymentId", "pay_demo_1",
                "razorpaySignature", "demo-signature"))
                .andExpect(status().isOk());

        // A missing signature must fail verification even in demo mode.
        postRequest("/api/payments/verify", null, Map.of(
                "razorpayOrderId", order.get("id").asText(),
                "razorpayPaymentId", "pay_demo_1",
                "razorpaySignature", ""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidOrderAmountIsRejected() throws Exception {
        postRequest("/api/payments/create-order", null, Map.of("amount", 0))
                .andExpect(status().isBadRequest());
    }
}
