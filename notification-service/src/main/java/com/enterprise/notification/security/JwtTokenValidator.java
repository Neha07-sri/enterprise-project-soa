package com.enterprise.notification.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtTokenValidator {

    private final SecretKey key;

    public JwtTokenValidator(@Value("${jwt.secret}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT secret must be configured and at least 32 bytes (256 bits) long");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public NotificationAuthPrincipal parseAndValidate(String token) {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            if (claims.getExpiration() == null || claims.getExpiration().before(new Date())) {
                return null;
            }
            String email = claims.getSubject();
            Object roleObj = claims.get("role");
            String role = roleObj != null ? roleObj.toString() : null;
            if (email == null || email.isBlank() || role == null || role.isBlank()) {
                return null;
            }
            Long userId = null;
            Object userIdObj = claims.get("userId");
            if (userIdObj instanceof Number num) {
                userId = num.longValue();
            } else if (userIdObj != null) {
                try {
                    userId = Long.parseLong(userIdObj.toString());
                } catch (NumberFormatException ignored) {
                }
            }
            return new NotificationAuthPrincipal(email.trim(), role.trim(), userId, false);
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }
}
