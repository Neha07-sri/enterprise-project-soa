package com.enterprise.gateway.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private static final String SECRET = "testOnlyJwtSigningSecretKeyForUnitAndGatewayTests2026Minimum256BitsLong!";
    private JwtUtil jwtUtil;
    private SecretKey signingKey;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(SECRET);
        signingKey = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void validTokenExtractsUsernameAndRole() {
        String token = Jwts.builder()
                .setClaims(Map.of("role", "ADMIN"))
                .setSubject("admin@company.com")
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(signingKey)
                .compact();

        assertThat(jwtUtil.isTokenValid(token)).isTrue();
        assertThat(jwtUtil.isTokenExpired(token)).isFalse();
        assertThat(jwtUtil.extractUsername(token)).isEqualTo("admin@company.com");
        assertThat(jwtUtil.extractRole(token)).isEqualTo("ADMIN");
    }

    @Test
    void expiredTokenIsRejectedAndFlaggedExpired() {
        String expired = Jwts.builder()
                .setClaims(Map.of("role", "RECRUITER"))
                .setSubject("recruiter@company.com")
                .setIssuedAt(new Date(System.currentTimeMillis() - 120_000))
                .setExpiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(signingKey)
                .compact();

        assertThat(jwtUtil.isTokenValid(expired)).isFalse();
        assertThat(jwtUtil.isTokenExpired(expired)).isTrue();
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = Jwts.builder()
                .setClaims(Map.of("role", "CANDIDATE"))
                .setSubject("candidate@company.com")
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(signingKey)
                .compact();

        String tampered = token.substring(0, token.length() - 4) + "XXXX";
        assertThat(jwtUtil.isTokenValid(tampered)).isFalse();
    }

    @Test
    void missingRoleClaimReturnsNullNotDefaultRole() {
        String tokenWithoutRole = Jwts.builder()
                .setSubject("user@company.com")
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(signingKey)
                .compact();

        assertThat(jwtUtil.extractRole(tokenWithoutRole)).isNull();
    }

    @Test
    void shortSecretThrowsIllegalStateException() {
        assertThatThrownBy(() -> new JwtUtil("too-short-secret"))
                .isInstanceOf(IllegalStateException.class);
    }
}
