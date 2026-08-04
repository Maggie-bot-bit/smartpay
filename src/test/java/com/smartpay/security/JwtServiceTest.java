package com.smartpay.security;

import com.smartpay.auth.AppUser;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pure unit tests for token creation and validation - no Spring context needed.
 */
class JwtServiceTest {
    private static final String SECRET = "unit-test-secret-that-is-long-enough-0123456789";

    private final JwtService jwtService = new JwtService(SECRET, 3600, 604800);

    @Test
    void refusesSecretsShorterThan32Characters() {
        assertThatThrownBy(() -> new JwtService("too-short", 3600, 604800))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 characters");
    }

    @Test
    void accessTokenRoundTripsUserIdAndRole() {
        AppUser user = demoUser(42L, "ADMIN");
        String token = jwtService.createAccessToken(user);

        JwtService.JwtPrincipal principal = jwtService.parse(token, JwtService.TYPE_ACCESS);
        assertThat(principal.userId()).isEqualTo(42L);
        assertThat(principal.role()).isEqualTo("ADMIN");
    }

    @Test
    void accessTokenCannotBeUsedAsRefreshTokenAndViceVersa() {
        AppUser user = demoUser(7L, "USER");
        String accessToken = jwtService.createAccessToken(user);
        String refreshToken = jwtService.createRefreshToken(user);

        assertThatThrownBy(() -> jwtService.parse(accessToken, JwtService.TYPE_REFRESH))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> jwtService.parse(refreshToken, JwtService.TYPE_ACCESS))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokensAreRejected() {
        JwtService expiringService = new JwtService(SECRET, -10, -10);
        String token = expiringService.createAccessToken(demoUser(1L, "USER"));

        assertThatThrownBy(() -> expiringService.parse(token, JwtService.TYPE_ACCESS))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void tokensSignedWithADifferentSecretAreRejected() {
        JwtService other = new JwtService("another-secret-that-is-also-long-enough-987654", 3600, 604800);
        String foreignToken = other.createAccessToken(demoUser(9L, "USER"));

        assertThatThrownBy(() -> jwtService.parse(foreignToken, JwtService.TYPE_ACCESS))
                .isInstanceOf(JwtException.class);
    }

    private AppUser demoUser(Long id, String role) {
        AppUser user = new AppUser();
        ReflectionTestUtils.setField(user, "id", id);
        user.setFullName("Unit Test");
        user.setEmail("unit@smartpay.dev");
        user.setRole(role);
        return user;
    }
}
