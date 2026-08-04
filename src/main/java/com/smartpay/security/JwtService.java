package com.smartpay.security;

import com.smartpay.auth.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final Key key;
    private final long accessTtlSeconds;
    private final long refreshTtlSeconds;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.access-ttl-seconds}") long accessTtlSeconds,
                      @Value("${app.jwt.refresh-ttl-seconds}") long refreshTtlSeconds) {
        if (secret == null || secret.trim().length() < 32) {
            throw new IllegalStateException(
                    "app.jwt.secret must be at least 32 characters. Set the JWT_SECRET environment variable.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTtlSeconds = accessTtlSeconds;
        this.refreshTtlSeconds = refreshTtlSeconds;
    }

    public String createAccessToken(AppUser user) {
        return createToken(user, accessTtlSeconds, TYPE_ACCESS);
    }

    public String createRefreshToken(AppUser user) {
        return createToken(user, refreshTtlSeconds, TYPE_REFRESH);
    }

    private String createToken(AppUser user, long ttlSeconds, String type) {
        Instant now = Instant.now();
        return Jwts.builder()
                .setSubject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole())
                .claim("typ", type)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    public JwtPrincipal parse(String token, String expectedType) {
        Claims claims = Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token).getBody();
        String type = claims.get("typ", String.class);
        if (!expectedType.equals(type)) {
            throw new JwtException("Token type mismatch: expected " + expectedType);
        }
        return new JwtPrincipal(Long.valueOf(claims.getSubject()), claims.get("role", String.class));
    }

    public record JwtPrincipal(Long userId, String role) {
    }
}
