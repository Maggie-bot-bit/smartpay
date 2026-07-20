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

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:smartpay_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.rate-limit.enabled=false",
        "OUTBOX_PUBLISH_DELAY_MS=60000"
})
class SmartPayFlowTest {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registerLoginAndLoadDashboard() throws Exception {
        String email = "flow-user@smartpay.dev";
        register("Flow User", email);

        JsonNode login = login(email);
        assertThat(login.get("accessToken").asText()).isNotBlank();

        JsonNode dashboard = getJson("/api/finance/dashboard", login.get("accessToken").asText());
        assertThat(dashboard.get("accountCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(new BigDecimal(dashboard.get("totalBalance").asText())).isEqualByComparingTo("25000.00");
    }

    @Test
    void transferIsIdempotent() throws Exception {
        String senderEmail = "sender-flow@smartpay.dev";
        String receiverEmail = "receiver-flow@smartpay.dev";
        register("Sender Flow", senderEmail);
        register("Receiver Flow", receiverEmail);

        String token = login(senderEmail).get("accessToken").asText();
        long fromAccountId = getJson("/api/finance/dashboard", token)
                .get("accounts").get(0).get("id").asLong();

        Map<String, Object> request = Map.of(
                "fromAccountId", fromAccountId,
                "recipientEmail", receiverEmail,
                "amount", "750.00",
                "category", "TRANSFER",
                "description", "Idempotency test",
                "idempotencyKey", "idem-flow-001",
                "paymentMethod", "UPI"
        );

        JsonNode first = postJson("/api/payments/transfer", token, request);
        JsonNode second = postJson("/api/payments/transfer", token, request);

        assertThat(second.get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(second.get("status").asText()).isEqualTo("SUCCESS");

        JsonNode dashboard = getJson("/api/finance/dashboard", token);
        assertThat(new BigDecimal(dashboard.get("totalBalance").asText())).isEqualByComparingTo("24250.00");
    }

    private void register(String fullName, String email) throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", fullName,
                                "email", email,
                                "password", "Smart@123"
                        ))))
                .andExpect(status().isOk());
    }

    private JsonNode login(String email) throws Exception {
        return objectMapper.readTree(mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "Smart@123"
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode getJson(String path, String token) throws Exception {
        return objectMapper.readTree(mvc.perform(get(path)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode postJson(String path, String token, Map<String, Object> payload) throws Exception {
        return objectMapper.readTree(mvc.perform(post(path)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }
}
