package com.smartpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartpay.support.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full lifecycle of payment links: creation, public lookup without auth,
 * payment by another user, idempotent retries, and self-payment rejection.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:smartpay_link_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.rate-limit.enabled=false",
        "OUTBOX_PUBLISH_DELAY_MS=60000"
})
class PaymentLinkFlowTest extends ApiTestBase {

    @Test
    void createLinkAndViewItPubliclyWithoutAuth() throws Exception {
        String ownerToken = registerAndToken(uniqueEmail("link-owner"));
        long accountId = firstAccountId(ownerToken);

        JsonNode link = postJson("/api/payment-links", ownerToken, Map.of(
                "destinationAccountId", accountId,
                "amount", "250.00",
                "currency", "INR",
                "description", "Coffee fund"));
        String code = link.get("code").asText();
        assertThat(code).hasSize(8);

        // Public lookup requires no token and must not reveal the destination account.
        JsonNode publicView = objectMapper.readTree(mvc.perform(get("/api/payment-links/public/" + code))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(publicView.has("destinationAccountId")).isFalse();
        assertThat(new java.math.BigDecimal(publicView.get("amount").asText())).isEqualByComparingTo("250.00");

        mvc.perform(get("/p/" + code)).andExpect(status().isOk());
        mvc.perform(get("/p/doesnotex")).andExpect(status().isNotFound());

        JsonNode list = getJson("/api/payment-links", ownerToken);
        assertThat(list.toString()).contains(code);
    }

    @Test
    void payingALinkMovesMoneyAndIsIdempotent() throws Exception {
        String ownerToken = registerAndToken(uniqueEmail("link-seller"));
        String payerToken = registerAndToken(uniqueEmail("link-buyer"));
        long ownerAccountId = firstAccountId(ownerToken);
        long payerAccountId = firstAccountId(payerToken);

        String code = postJson("/api/payment-links", ownerToken, Map.of(
                "destinationAccountId", ownerAccountId,
                "amount", "499.00",
                "description", "Demo product"))
                .get("code").asText();

        String idempotencyKey = UUID.randomUUID().toString();
        Map<String, Object> payRequest = Map.of(
                "fromAccountId", payerAccountId,
                "idempotencyKey", idempotencyKey);

        JsonNode first = postJson("/api/payment-links/" + code + "/pay", payerToken, payRequest);
        assertThat(first.get("status").asText()).isEqualTo("SUCCESS");
        assertThat(first.get("category").asText()).isEqualTo("PAYMENT_LINK");

        // Retrying with the same idempotency key must not charge twice.
        JsonNode second = postJson("/api/payment-links/" + code + "/pay", payerToken, payRequest);
        assertThat(second.get("id").asLong()).isEqualTo(first.get("id").asLong());

        assertThat(totalBalance(ownerToken)).isEqualByComparingTo("25499.00");
        assertThat(totalBalance(payerToken)).isEqualByComparingTo("24501.00");
    }

    @Test
    void ownerCannotPayTheirOwnLink() throws Exception {
        String ownerToken = registerAndToken(uniqueEmail("self-payer"));
        long accountId = firstAccountId(ownerToken);

        String code = postJson("/api/payment-links", ownerToken, Map.of(
                "destinationAccountId", accountId,
                "amount", "100.00",
                "description", "Own link"))
                .get("code").asText();

        postRequest("/api/payment-links/" + code + "/pay", ownerToken, Map.of(
                "fromAccountId", accountId,
                "idempotencyKey", UUID.randomUUID().toString()))
                .andExpect(status().isConflict());
    }
}
