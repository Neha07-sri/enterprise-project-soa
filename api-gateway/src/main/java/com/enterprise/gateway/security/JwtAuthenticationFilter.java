package com.enterprise.gateway.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    @Autowired
    private JwtUtil jwtUtil;

    private static final List<String> PUBLIC_ENDPOINTS = List.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/validate",
            "/api/auth/forgot-password/",
            "/actuator/health",
            "/eureka"
    );

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        // Allow OPTIONS requests (CORS preflight) and open endpoints
        if ("OPTIONS".equalsIgnoreCase(request.getMethod().name()) || isPublicEndpoint(path)) {
            return chain.filter(exchange);
        }

        if (!request.getHeaders().containsKey(HttpHeaders.AUTHORIZATION)) {
            return onError(exchange, "Missing Authorization Header", HttpStatus.UNAUTHORIZED);
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return onError(exchange, "Invalid Authorization Header Format", HttpStatus.UNAUTHORIZED);
        }

        String token = authHeader.substring(7);
        if (jwtUtil.isTokenExpired(token)) {
            return onError(exchange, "Invalid or Expired JWT Token: Token has expired", HttpStatus.UNAUTHORIZED);
        }
        if (!jwtUtil.isTokenValid(token)) {
            return onError(exchange, "Invalid or Expired JWT Token", HttpStatus.UNAUTHORIZED);
        }

        String username = jwtUtil.extractUsername(token);
        String role = jwtUtil.extractRole(token);
        String userId = jwtUtil.extractUserId(token);

        if (!isAuthorized(path, request.getMethod().name(), role)) {
            return onError(exchange, "Access Denied: Role " + role + " is not authorized for this resource", HttpStatus.FORBIDDEN);
        }

        // Strip any client-supplied identity headers before attaching JWT-verified identity
        ServerHttpRequest modifiedRequest = request.mutate()
                .headers(headers -> {
                    headers.remove("X-User-Email");
                    headers.remove("X-User-Roles");
                    headers.remove("X-User-Id");
                    headers.remove("X-Internal-Service-Key");
                    if (username != null) {
                        headers.set("X-User-Email", username);
                    }
                    if (role != null) {
                        headers.set("X-User-Roles", role);
                    }
                    if (userId != null) {
                        headers.set("X-User-Id", userId);
                    }
                })
                .build();

        return chain.filter(exchange.mutate().request(modifiedRequest).build());
    }

    private boolean isAuthorized(String path, String method, String role) {
        if (role == null || role.isBlank()) return false;
        String r = role.toUpperCase().startsWith("ROLE_") ? role.substring(5).toUpperCase() : role.toUpperCase();

        // ADMIN has full access to all endpoints
        if ("ADMIN".equals(r)) {
            return true;
        }

        // HR / HR_MANAGER: full recruitment access, read-only user lookup (cannot mutate users/roles)
        if ("HR".equals(r) || "HR_MANAGER".equals(r)) {
            if (path.startsWith("/api/auth/users")) {
                return "GET".equalsIgnoreCase(method);
            }
            return true;
        }

        // RECRUITER: full recruitment access, read-only interviewer/recruiter lookup only
        if ("RECRUITER".equals(r)) {
            if (path.startsWith("/api/auth/users")) {
                return "GET".equalsIgnoreCase(method)
                        && (path.equals("/api/auth/users/interviewers") || path.equals("/api/auth/users/recruiters"));
            }
            return true;
        }

        // INTERVIEWER: read-only recruitment context + assigned interview list & feedback submission only
        if ("INTERVIEWER".equals(r)) {
            if (path.startsWith("/api/auth/users")) {
                return false;
            }
            if (path.startsWith("/api/jobs") || path.startsWith("/api/candidates")
                    || path.startsWith("/api/applications") || path.startsWith("/api/pipeline")) {
                return "GET".equalsIgnoreCase(method);
            }
            if (path.startsWith("/api/interviews")) {
                if ("GET".equalsIgnoreCase(method)) {
                    return true;
                }
                return "PUT".equalsIgnoreCase(method) && path.matches("^/api/interviews/\\d+/feedback$");
            }
            if (path.startsWith("/api/notifications")) {
                return "GET".equalsIgnoreCase(method)
                        || ("PUT".equalsIgnoreCase(method) && path.matches("^/api/notifications/\\d+/read$"));
            }
            return false;
        }

        // CANDIDATE: self-service job browse, own profile, own applications, own interviews, own notifications
        if ("CANDIDATE".equals(r)) {
            if (path.startsWith("/api/auth/users") || path.startsWith("/api/pipeline")) {
                return false;
            }
            if (path.startsWith("/api/jobs")) {
                return "GET".equalsIgnoreCase(method);
            }
            if (path.startsWith("/api/candidates")) {
                if ("GET".equalsIgnoreCase(method)) {
                    return !path.equals("/api/candidates") && !path.equals("/api/candidates/");
                }
                if ("POST".equalsIgnoreCase(method)) {
                    return path.equals("/api/candidates") || path.equals("/api/candidates/");
                }
                if ("PUT".equalsIgnoreCase(method)) {
                    return path.matches("^/api/candidates/\\d+$");
                }
                return false;
            }
            if (path.startsWith("/api/applications")) {
                if ("POST".equalsIgnoreCase(method)) {
                    return path.equals("/api/applications") || path.equals("/api/applications/");
                }
                if ("GET".equalsIgnoreCase(method)) {
                    return path.matches("^/api/applications/\\d+$")
                            || path.matches("^/api/applications/candidate/\\d+$");
                }
                return false;
            }
            if (path.startsWith("/api/interviews")) {
                return "GET".equalsIgnoreCase(method);
            }
            if (path.startsWith("/api/notifications")) {
                if ("GET".equalsIgnoreCase(method)) {
                    return true;
                }
                return "PUT".equalsIgnoreCase(method) && path.matches("^/api/notifications/\\d+/read$");
            }
            return false;
        }

        return false;
    }

    private boolean isPublicEndpoint(String path) {
        return PUBLIC_ENDPOINTS.stream().anyMatch(path::startsWith);
    }

    private Mono<Void> onError(ServerWebExchange exchange, String errMessage, HttpStatus httpStatus) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(httpStatus);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String jsonResponse = String.format(
                "{\"timestamp\":\"%s\",\"status\":%d,\"error\":\"%s\",\"message\":\"%s\"}",
                java.time.Instant.now().toString(),
                httpStatus.value(),
                httpStatus.getReasonPhrase(),
                errMessage
        );

        byte[] bytes = jsonResponse.getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
    }

    @Override
    public int getOrder() {
        return -1; // Highest priority filter
    }
}
