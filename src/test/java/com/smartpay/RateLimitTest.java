package com.smartpay;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Proves the fixed-window rate limiter kicks in on the login endpoint
 * and exposes the standard X-RateLimit-* headers.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:smartpay_ratelimit_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.rate-limit.enabled=true",
        "app.rate-limit.login-per-minute=3",
        "OUTBOX_PUBLISH_DELAY_MS=60000"
})
class RateLimitTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void repeatedLoginAttemptsGetThrottledWith429() throws Exception {
        List<Integer> statuses = new ArrayList<>();
        String limitHeader = null;

        for (int attempt = 0; attempt < 6; attempt++) {
            MockHttpServletResponse response = mvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "email", "brute-force@smartpay.dev",
                                    "password", "WrongPassword@1"))))
                    .andReturn().getResponse();
            statuses.add(response.getStatus());
            limitHeader = response.getHeader("X-RateLimit-Limit");
        }

        assertThat(statuses).contains(429);
        assertThat(limitHeader).isEqualTo("3");
    }
}
