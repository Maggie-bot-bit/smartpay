package com.smartpay.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {
    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final boolean enabled;
    private final int loginLimit;
    private final int transferLimit;

    public RateLimitFilter(@Value("${app.rate-limit.enabled}") boolean enabled,
                           @Value("${app.rate-limit.login-per-minute}") int loginLimit,
                           @Value("${app.rate-limit.transfer-per-minute}") int transferLimit) {
        this.enabled = enabled;
        this.loginLimit = loginLimit;
        this.transferLimit = transferLimit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        int limit = limitFor(request);
        if (!enabled || limit == 0) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = request.getRemoteAddr() + ":" + request.getMethod() + ":" + request.getRequestURI();
        Window window = windows.compute(key, (ignored, current) -> {
            long now = Instant.now().getEpochSecond();
            if (current == null || now >= current.resetAtEpochSecond()) {
                return new Window(1, now + 60);
            }
            return new Window(current.count() + 1, current.resetAtEpochSecond());
        });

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

    private int limitFor(HttpServletRequest request) {
        if ("POST".equals(request.getMethod()) && "/api/auth/login".equals(request.getRequestURI())) {
            return loginLimit;
        }
        if ("POST".equals(request.getMethod()) && "/api/payments/transfer".equals(request.getRequestURI())) {
            return transferLimit;
        }
        return 0;
    }

    private record Window(int count, long resetAtEpochSecond) {
    }
}
