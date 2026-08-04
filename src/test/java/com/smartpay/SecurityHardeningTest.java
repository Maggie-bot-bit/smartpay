package com.smartpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:smartpay_security_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.rate-limit.enabled=false",
        "OUTBOX_PUBLISH_DELAY_MS=60000"
})
class SecurityHardeningTest {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void refreshRejectsAccessTokenButAcceptsRefreshToken() throws Exception {
        JsonNode auth = registerAndLogin("refresh-guard");

        mvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", auth.get("accessToken").asText()))))
                .andExpect(status().isUnauthorized());

        JsonNode refreshed = objectMapper.readTree(mvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", auth.get("refreshToken").asText()))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(refreshed.get("accessToken").asText()).isNotBlank();
    }

    @Test
    void selfTransferIsRejected() throws Exception {
        String email = uniqueEmail("self-transfer");
        JsonNode auth = registerAndLogin(email);
        String token = auth.get("accessToken").asText();
        long accountId = firstAccountId(token);

        transferRequest(token, accountId, email, "100.00")
                .andExpect(status().isBadRequest());
    }

    @Test
    void riskEndpointsRequireAdminRole() throws Exception {
        JsonNode auth = registerAndLogin("no-admin");
        String token = auth.get("accessToken").asText();

        mvc.perform(get("/api/payments/transfers/pending")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/payments/transfers/1/review")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("approve", true))))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/payments/transfers/1/reverse")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "test"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void transfersAboveLimitRequireVerifiedKyc() throws Exception {
        String senderEmail = uniqueEmail("kyc-sender");
        String receiverEmail = uniqueEmail("kyc-receiver");
        JsonNode sender = registerAndLogin(senderEmail);
        registerAndLogin(receiverEmail);
        String token = sender.get("accessToken").asText();
        long accountId = firstAccountId(token);

        transferRequest(token, accountId, receiverEmail, "15000.00")
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/kyc/submit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("pan", "ABCDE1234F", "phone", "9999999999"))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/kyc/verify-otp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("otp", "123456"))))
                .andExpect(status().isOk());

        JsonNode result = objectMapper.readTree(transferRequest(token, accountId, receiverEmail, "15000.00")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(result.get("status").asText()).isEqualTo("SUCCESS");
    }

    @Test
    void adminCanReviewFlaggedTransfer() throws Exception {
        String senderEmail = uniqueEmail("flag-sender");
        String receiverEmail = uniqueEmail("risk-receiver");
        JsonNode sender = registerAndLogin(senderEmail);
        registerAndLogin(receiverEmail);
        String senderToken = sender.get("accessToken").asText();
        long accountId = firstAccountId(senderToken);

        JsonNode flagged = objectMapper.readTree(transferRequest(senderToken, accountId, receiverEmail, "500.00")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(flagged.get("status").asText()).isEqualTo("PENDING");
        assertThat(flagged.get("riskFlagged").asBoolean()).isTrue();

        JsonNode listed = objectMapper.readTree(mvc.perform(get("/api/payments/transfers")
                        .param("status", "PENDING")
                        .param("query", "risk")
                        .header("Authorization", "Bearer " + senderToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(listed.get("count").asLong()).isEqualTo(1);
        assertThat(listed.get("transfers").get(0).get("id").asLong()).isEqualTo(flagged.get("id").asLong());

        String adminToken = login("admin@smartpay.dev", "password").get("accessToken").asText();
        JsonNode reviewed = objectMapper.readTree(mvc.perform(
                        post("/api/payments/transfers/" + flagged.get("id").asLong() + "/review")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(
                                        Map.of("approve", true, "note", "Looks fine"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(reviewed.get("status").asText()).isEqualTo("SUCCESS");
    }

    @Test
    void accountWithBalanceCannotBeClosed() throws Exception {
        JsonNode auth = registerAndLogin("closer");
        String token = auth.get("accessToken").asText();
        long accountId = firstAccountId(token);

        mvc.perform(patch("/api/finance/accounts/" + accountId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "CLOSED"))))
                .andExpect(status().isConflict());

        mvc.perform(patch("/api/finance/accounts/" + accountId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "BANANA"))))
                .andExpect(status().isBadRequest());
    }

    private ResultActions transferRequest(String token, long fromAccountId, String recipientEmail, String amount)
            throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("fromAccountId", fromAccountId);
        request.put("recipientEmail", recipientEmail);
        request.put("amount", amount);
        request.put("idempotencyKey", UUID.randomUUID().toString());
        return mvc.perform(post("/api/payments/transfer")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }

    private JsonNode registerAndLogin(String prefix) throws Exception {
        String email = prefix.contains("@") ? prefix : uniqueEmail(prefix);
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Test User",
                                "email", email,
                                "password", "Smart@123"
                        ))))
                .andExpect(status().isOk());
        return login(email, "Smart@123");
    }

    private JsonNode login(String email, String password) throws Exception {
        return objectMapper.readTree(mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private long firstAccountId(String token) throws Exception {
        return objectMapper.readTree(mvc.perform(get("/api/finance/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString())
                .get("accounts").get(0).get("id").asLong();
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@smartpay.dev";
    }
}
