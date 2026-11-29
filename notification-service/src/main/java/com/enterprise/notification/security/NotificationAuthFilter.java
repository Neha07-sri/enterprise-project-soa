package com.enterprise.notification.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Authenticates callers exclusively from a signed Bearer JWT or a trusted internal service key.
 * Never trusts raw X-User-Email or X-User-Roles headers directly to prevent direct-to-service spoofing.
 */
@Component
public class NotificationAuthFilter extends OncePerRequestFilter {

    public static final String INTERNAL_SERVICE_HEADER = "X-Internal-Service-Key";

    private final JwtTokenValidator jwtTokenValidator;
    private final String internalServiceKey;

    public NotificationAuthFilter(
            JwtTokenValidator jwtTokenValidator,
            @Value("${internal.service.key:}") String internalServiceKey) {
        this.jwtTokenValidator = jwtTokenValidator;
        this.internalServiceKey = internalServiceKey;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        String serviceHeader = request.getHeader(INTERNAL_SERVICE_HEADER);

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            NotificationAuthPrincipal principal = jwtTokenValidator.parseAndValidate(token);
            if (principal != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                String normalizedRole = principal.role().toUpperCase();
                String authority = normalizedRole.startsWith("ROLE_") ? normalizedRole : "ROLE_" + normalizedRole;
                UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                        principal, null, List.of(new SimpleGrantedAuthority(authority)));
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        } else if (serviceHeader != null && !serviceHeader.isBlank()
                && internalServiceKey != null && !internalServiceKey.isBlank()
                && MessageDigest.isEqual(
                        serviceHeader.getBytes(StandardCharsets.UTF_8),
                        internalServiceKey.getBytes(StandardCharsets.UTF_8))) {
            NotificationAuthPrincipal principal = new NotificationAuthPrincipal(
                    "internal-service@talentflow.local", "INTERNAL_SERVICE", null, true);
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    principal, null, List.of(new SimpleGrantedAuthority("ROLE_INTERNAL_SERVICE")));
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        filterChain.doFilter(request, response);
    }
}
