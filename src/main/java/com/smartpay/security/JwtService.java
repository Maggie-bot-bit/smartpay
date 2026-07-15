package com.smartpay.security;

import com.smartpay.auth.AppUser;
import io.jsonwebtoken.Claims;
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
    private final Key key;

    public JwtService(@Value("${app.jwt.secret}") String secret) {
        String normalized = secret.length() < 32 ? secret + "01234567890123456789012345678901" : secret;
        this.key = Keys.hmacShaKeyFor(normalized.substring(0, Math.max(32, normalized.length())).getBytes(StandardCharsets.UTF_8));
    }

    public String createToken(AppUser user, long ttlSeconds) {
        Instant now = Instant.now();
        return Jwts.builder()
                .setSubject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole())
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    public JwtPrincipal parse(String token) {
        Claims claims = Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token).getBody();
        return new JwtPrincipal(Long.valueOf(claims.getSubject()), claims.get("role", String.class));
    }

    public Long parseUserId(String token) {
        return parse(token).userId();
    }

    public record JwtPrincipal(Long userId, String role) {
    }
}
