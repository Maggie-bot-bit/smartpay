package com.smartpay.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared helpers for MockMvc integration tests: register/login users,
 * perform authenticated JSON requests, and read balances.
 */
public abstract class ApiTestBase {
    public static final String PASSWORD = "Smart@123";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper objectMapper;

    protected String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@smartpay.dev";
    }

    protected String registerAndToken(String email) throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Test User",
                                "email", email,
                                "password", PASSWORD
                        ))))
                .andExpect(status().isOk());
        return loginToken(email, PASSWORD);
    }

    protected String loginToken(String email, String password) throws Exception {
        return objectMapper.readTree(mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    protected JsonNode getJson(String path, String token) throws Exception {
        return objectMapper.readTree(mvc.perform(get(path)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    protected ResultActions postRequest(String path, String token, Map<String, Object> payload) throws Exception {
        var builder = post(path).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload));
        if (token != null) {
            builder = builder.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(builder);
    }

    protected JsonNode postJson(String path, String token, Map<String, Object> payload) throws Exception {
        return objectMapper.readTree(postRequest(path, token, payload)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    protected ResultActions patchRequest(String path, String token, Map<String, Object> payload) throws Exception {
        return mvc.perform(patch(path)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload)));
    }

    protected long firstAccountId(String token) throws Exception {
        return getJson("/api/finance/dashboard", token).get("accounts").get(0).get("id").asLong();
    }

    protected BigDecimal totalBalance(String token) throws Exception {
        return new BigDecimal(getJson("/api/finance/dashboard", token).get("totalBalance").asText());
    }

    protected ResultActions transferRequest(String token, long fromAccountId, String recipientEmail, String amount)
            throws Exception {
        return postRequest("/api/payments/transfer", token, Map.of(
                "fromAccountId", fromAccountId,
                "recipientEmail", recipientEmail,
                "amount", amount,
                "idempotencyKey", UUID.randomUUID().toString()
        ));
    }
}
