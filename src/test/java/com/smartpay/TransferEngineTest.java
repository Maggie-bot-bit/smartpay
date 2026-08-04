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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Edge cases and admin flows of the money-movement engine:
 * fund checks, account status rules, ownership, validation, refunds, and reversals.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:smartpay_engine_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.rate-limit.enabled=false",
        "OUTBOX_PUBLISH_DELAY_MS=60000"
})
class TransferEngineTest extends ApiTestBase {

    @Test
    void insufficientFundsAreRejected() throws Exception {
        String senderToken = registerAndToken(uniqueEmail("poor-sender"));
        String receiverEmail = uniqueEmail("receiver");
        registerAndToken(receiverEmail);
        long accountId = firstAccountId(senderToken);

        // Drain the 25,000 demo balance down to 500.
        postJson("/api/finance/transactions", senderToken, Map.of(
                "accountId", accountId, "type", "DEBIT", "amount", "24500.00", "category", "GENERAL"));

        transferRequest(senderToken, accountId, receiverEmail, "1000.00")
                .andExpect(status().isConflict());
        assertThat(totalBalance(senderToken)).isEqualByComparingTo("500.00");
    }

    @Test
    void frozenAccountCannotSendMoney() throws Exception {
        String senderToken = registerAndToken(uniqueEmail("frozen-sender"));
        String receiverEmail = uniqueEmail("receiver");
        registerAndToken(receiverEmail);
        long accountId = firstAccountId(senderToken);

        patchRequest("/api/finance/accounts/" + accountId + "/status", senderToken, Map.of("status", "FROZEN"))
                .andExpect(status().isOk());

        transferRequest(senderToken, accountId, receiverEmail, "100.00")
                .andExpect(status().isConflict());
    }

    @Test
    void unknownRecipientReturns404() throws Exception {
        String senderToken = registerAndToken(uniqueEmail("lonely-sender"));
        long accountId = firstAccountId(senderToken);

        transferRequest(senderToken, accountId, "nobody-here@smartpay.dev", "100.00")
                .andExpect(status().isNotFound());
    }

    @Test
    void cannotSendFromSomeoneElsesAccount() throws Exception {
        String victimToken = registerAndToken(uniqueEmail("victim"));
        String attackerToken = registerAndToken(uniqueEmail("attacker"));
        String receiverEmail = uniqueEmail("receiver");
        registerAndToken(receiverEmail);
        long victimAccountId = firstAccountId(victimToken);

        transferRequest(attackerToken, victimAccountId, receiverEmail, "100.00")
                .andExpect(status().isForbidden());
        assertThat(totalBalance(victimToken)).isEqualByComparingTo("25000.00");
    }

    @Test
    void malformedAmountsAreRejected() throws Exception {
        String senderToken = registerAndToken(uniqueEmail("validator"));
        String receiverEmail = uniqueEmail("receiver");
        registerAndToken(receiverEmail);
        long accountId = firstAccountId(senderToken);

        transferRequest(senderToken, accountId, receiverEmail, "100.999")
                .andExpect(status().isBadRequest());
        transferRequest(senderToken, accountId, receiverEmail, "-50.00")
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectedReviewRefundsTheSender() throws Exception {
        String senderToken = registerAndToken(uniqueEmail("refund-sender"));
        String riskyEmail = uniqueEmail("risk-recipient");
        registerAndToken(riskyEmail);
        long accountId = firstAccountId(senderToken);

        JsonNode flagged = objectMapper.readTree(transferRequest(senderToken, accountId, riskyEmail, "800.00")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(flagged.get("status").asText()).isEqualTo("PENDING");
        assertThat(totalBalance(senderToken)).isEqualByComparingTo("24200.00");

        String adminToken = loginToken("admin@smartpay.dev", "password");
        JsonNode reviewed = postJson("/api/payments/transfers/" + flagged.get("id").asLong() + "/review",
                adminToken, Map.of("approve", false, "note", "Suspicious"));
        assertThat(reviewed.get("status").asText()).isEqualTo("FAILED");
        assertThat(totalBalance(senderToken)).isEqualByComparingTo("25000.00");
    }

    @Test
    void reversalRestoresBothBalancesAndIsFinal() throws Exception {
        String senderToken = registerAndToken(uniqueEmail("rev-sender"));
        String receiverEmail = uniqueEmail("rev-receiver");
        String receiverToken = registerAndToken(receiverEmail);
        long accountId = firstAccountId(senderToken);

        JsonNode transfer = objectMapper.readTree(transferRequest(senderToken, accountId, receiverEmail, "1200.00")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(transfer.get("status").asText()).isEqualTo("SUCCESS");
        assertThat(totalBalance(receiverToken)).isEqualByComparingTo("26200.00");

        String adminToken = loginToken("admin@smartpay.dev", "password");
        String reversePath = "/api/payments/transfers/" + transfer.get("id").asLong() + "/reverse";
        JsonNode reversed = postJson(reversePath, adminToken, Map.of("reason", "Fraud report"));
        assertThat(reversed.get("status").asText()).isEqualTo("REVERSED");
        assertThat(totalBalance(senderToken)).isEqualByComparingTo("25000.00");
        assertThat(totalBalance(receiverToken)).isEqualByComparingTo("25000.00");

        // A reversed transfer cannot be reversed again.
        postRequest(reversePath, adminToken, Map.of("reason", "Twice"))
                .andExpect(status().isConflict());
    }

    @Test
    void duplicateIdempotencyKeyReturnsOriginalTransfer() throws Exception {
        String senderToken = registerAndToken(uniqueEmail("idem-sender"));
        String receiverEmail = uniqueEmail("idem-receiver");
        registerAndToken(receiverEmail);
        long accountId = firstAccountId(senderToken);
        String key = UUID.randomUUID().toString();

        Map<String, Object> request = Map.of(
                "fromAccountId", accountId,
                "recipientEmail", receiverEmail,
                "amount", "300.00",
                "idempotencyKey", key);

        JsonNode first = postJson("/api/payments/transfer", senderToken, request);
        JsonNode second = postJson("/api/payments/transfer", senderToken, request);
        assertThat(second.get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(totalBalance(senderToken)).isEqualByComparingTo("24700.00");
    }
}
