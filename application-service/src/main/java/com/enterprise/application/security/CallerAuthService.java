package com.enterprise.application.security;

import com.enterprise.application.exception.UnauthorizedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;

@Component
public class CallerAuthService {

    private final SecretKey signingKey;
    private final String internalServiceKey;

    public CallerAuthService(
            @Value("${jwt.secret:}") String jwtSecret,
            @Value("${internal.service.key:}") String internalServiceKey) {
        if (jwtSecret != null && jwtSecret.getBytes(StandardCharsets.UTF_8).length >= 32) {
            this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        } else {
            this.signingKey = null;
        }
        this.internalServiceKey = internalServiceKey != null ? internalServiceKey.trim() : "";
    }

    public CallerContext requireCaller(HttpServletRequest request) {
        String providedKey = request.getHeader("X-Internal-Service-Key");
        if (!internalServiceKey.isEmpty() && providedKey != null
                && MessageDigest.isEqual(
                        internalServiceKey.getBytes(StandardCharsets.UTF_8),
                        providedKey.trim().getBytes(StandardCharsets.UTF_8))) {
            return new CallerContext("internal-service", "ADMIN", null, true);
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new UnauthorizedException("Missing or invalid Authorization header");
        }
        if (signingKey == null) {
            throw new UnauthorizedException("JWT verification key is not configured");
        }
        String token = authHeader.substring(7).trim();
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(signingKey)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            if (claims.getExpiration() == null || claims.getExpiration().before(new Date())) {
                throw new UnauthorizedException("JWT token has expired");
            }
            String email = claims.getSubject();
            Object roleObj = claims.get("role");
            String role = roleObj != null ? roleObj.toString() : null;
            if (email == null || email.isBlank() || role == null || role.isBlank()) {
                throw new UnauthorizedException("JWT token missing identity claims");
            }
            Long userId = null;
            Object uidObj = claims.get("userId");
            if (uidObj instanceof Number num) {
                userId = num.longValue();
            } else if (uidObj != null) {
                try {
                    userId = Long.parseLong(uidObj.toString());
                } catch (NumberFormatException ignored) {
                }
            }
            return new CallerContext(email.trim(), role.trim(), userId, false);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new UnauthorizedException("Invalid or expired JWT token");
        }
    }
}
