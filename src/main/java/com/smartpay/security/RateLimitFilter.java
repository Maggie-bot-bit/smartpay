package com.smartpay.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {
    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final boolean enabled;
    private final boolean redisEnabled;
    private final boolean trustForwarded;
    private final int loginLimit;
    private final int transferLimit;
    private final int paymentCreateLimit;
    private final StringRedisTemplate redis;

    public RateLimitFilter(@Value("${app.rate-limit.enabled}") boolean enabled,
                           @Value("${app.rate-limit.redis-enabled}") boolean redisEnabled,
                           @Value("${app.rate-limit.trust-forwarded}") boolean trustForwarded,
                           @Value("${app.rate-limit.login-per-minute}") int loginLimit,
                           @Value("${app.rate-limit.transfer-per-minute}") int transferLimit,
                           @Value("${app.rate-limit.payment-create-per-minute}") int paymentCreateLimit,
                           ObjectProvider<StringRedisTemplate> redis) {
        this.enabled = enabled;
        this.redisEnabled = redisEnabled;
        this.trustForwarded = trustForwarded;
        this.loginLimit = loginLimit;
        this.transferLimit = transferLimit;
        this.paymentCreateLimit = paymentCreateLimit;
        this.redis = redis.getIfAvailable();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        int limit = limitFor(request);
        if (!enabled || limit == 0) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = "rl:" + clientIp(request) + ":" + request.getMethod() + ":" + request.getRequestURI();
        Window window = currentWindow(key);

        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, limit - window.count())));
        response.setHeader("X-RateLimit-Reset", String.valueOf(window.resetAtEpochSecond()));

        if (window.count() > limit) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), Map.of(
                    "message", "Too many requests. Please retry after the rate-limit window resets.",
                    "retryAfterSeconds", Math.max(0, window.resetAtEpochSecond() - Instant.now().getEpochSecond())
            ));
            return;
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Behind the Nginx gateway every request shares the proxy's address, so honoring
     * X-Forwarded-For (only when explicitly trusted) keeps per-client limits meaningful.
     */
    private String clientIp(HttpServletRequest request) {
        if (trustForwarded) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    private int limitFor(HttpServletRequest request) {
        if ("POST".equals(request.getMethod()) && "/api/auth/login".equals(request.getRequestURI())) {
            return loginLimit;
        }
        if ("POST".equals(request.getMethod()) && "/api/payments/transfer".equals(request.getRequestURI())) {
            return transferLimit;
        }
        if ("POST".equals(request.getMethod()) && "/api/payments/create-order".equals(request.getRequestURI())) {
            return paymentCreateLimit;
        }
        return 0;
    }

    private Window currentWindow(String key) {
        if (redisEnabled && redis != null) {
            try {
                long now = Instant.now().getEpochSecond();
                long resetAt = now - (now % 60) + 60;
                String redisKey = key + ":" + resetAt;
                Long count = redis.opsForValue().increment(redisKey);
                if (count != null && count == 1) {
                    redis.expire(redisKey, Duration.ofSeconds(Math.max(1, resetAt - now + 5)));
                }
                return new Window(count == null ? 1 : count.intValue(), resetAt);
            } catch (RuntimeException ignored) {
                // Local demos should keep working if Redis is temporarily unavailable.
            }
        }
        return windows.compute(key, (ignored, current) -> {
            long now = Instant.now().getEpochSecond();
            if (current == null || now >= current.resetAtEpochSecond()) {
                return new Window(1, now + 60);
            }
            return new Window(current.count() + 1, current.resetAtEpochSecond());
        });
    }

    private record Window(int count, long resetAtEpochSecond) {
    }
}
