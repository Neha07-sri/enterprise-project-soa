package com.enterprise.gateway.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.ActiveProfiles;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class JwtAuthenticationFilterTest {

    @Autowired
    private JwtAuthenticationFilter filter;

    private static final String SECRET = "testOnlyJwtSigningSecretKeyForUnitAndGatewayTests2026Minimum256BitsLong!";

    private String mintToken(String email, String role, long offsetMs) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .setClaims(Map.of("role", role))
                .setSubject(email)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + offsetMs))
                .signWith(key)
                .compact();
    }

    @Test
    void publicAuthLoginBypassesJwtCheck() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/auth/login").build());
        AtomicBoolean invoked = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            invoked.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();
        assertThat(invoked.get()).isTrue();
    }

    @Test
    void publicForgotPasswordEndpointsBypassJwtCheck() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/forgot-password/request-otp").build());
        AtomicBoolean invoked = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            invoked.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();
        assertThat(invoked.get()).isTrue();
    }

    @Test
    void missingAuthorizationHeaderReturns401() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/candidates").build());
        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void invalidAuthorizationFormatReturns401() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/candidates")
                        .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz")
                        .build());
        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void tamperedJwtReturns401() {
        String validToken = mintToken("recruiter@company.com", "RECRUITER", 60_000);
        String tampered = validToken.substring(0, validToken.length() - 5) + "ABCDE";
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered)
                        .build());
        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void expiredJwtReturns401() {
        String expiredToken = mintToken("recruiter@company.com", "RECRUITER", -60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/candidates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken)
                        .build());

        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void candidateAccessingKanbanReturns403Forbidden() {
        String candidateToken = mintToken("candidate@company.com", "CANDIDATE", 60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/pipeline/kanban")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + candidateToken)
                        .build());

        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void candidateDeletingNotificationReturns403Forbidden() {
        String candidateToken = mintToken("candidate@company.com", "CANDIDATE", 60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.delete("/api/notifications/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + candidateToken)
                        .build());

        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void interviewerAccessingUsersReturns403Forbidden() {
        String interviewerToken = mintToken("interviewer@company.com", "INTERVIEWER", 60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/auth/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + interviewerToken)
                        .build());

        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void adminAccessingUsersIsAuthorizedAndPropagatesHeaders() {
        String adminToken = mintToken("admin@company.com", "ADMIN", 60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/auth/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .build());

        AtomicBoolean forwarded = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            forwarded.set(true);
            assertThat(ex.getRequest().getHeaders().getFirst("X-User-Email")).isEqualTo("admin@company.com");
            assertThat(ex.getRequest().getHeaders().getFirst("X-User-Roles")).isEqualTo("ADMIN");
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();
        assertThat(forwarded.get()).isTrue();
    }

    @Test
    void spoofedIdentityHeadersAreStrippedAndOverwrittenWithJwtClaims() {
        String candidateToken = mintToken("real.candidate@company.com", "CANDIDATE", 60_000);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + candidateToken)
                        .header("X-User-Email", "victim@company.com")
                        .header("X-User-Roles", "ADMIN")
                        .header("X-Internal-Service-Key", "forged-key")
                        .build());

        AtomicBoolean forwarded = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            forwarded.set(true);
            assertThat(ex.getRequest().getHeaders().getFirst("X-User-Email")).isEqualTo("real.candidate@company.com");
            assertThat(ex.getRequest().getHeaders().getFirst("X-User-Roles")).isEqualTo("CANDIDATE");
            assertThat(ex.getRequest().getHeaders().getFirst("X-Internal-Service-Key")).isNull();
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();
        assertThat(forwarded.get()).isTrue();
    }

    @Test
    void candidateCanMarkOwnNotificationReadButCannotModifyOrScheduleInterviews() {
        String candidateToken = mintToken("real.candidate@company.com", "CANDIDATE", 60_000);

        MockServerWebExchange markRead = MockServerWebExchange.from(
                MockServerHttpRequest.put("/api/notifications/5/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + candidateToken)
                        .build());
        AtomicBoolean readAllowed = new AtomicBoolean(false);
        filter.filter(markRead, ex -> {
            readAllowed.set(true);
            return Mono.empty();
        }).block();
        assertThat(readAllowed.get()).isTrue();

        MockServerWebExchange fullEditNotif = MockServerWebExchange.from(
                MockServerHttpRequest.put("/api/notifications/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + candidateToken)
                        .build());
        filter.filter(fullEditNotif, ex -> Mono.empty()).block();
        assertThat(fullEditNotif.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        MockServerWebExchange rescheduleInterview = MockServerWebExchange.from(
                MockServerHttpRequest.put("/api/interviews/1/reschedule")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + candidateToken)
                        .build());
        filter.filter(rescheduleInterview, ex -> Mono.empty()).block();
        assertThat(rescheduleInterview.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void roleMatrixEnforcesHrRecruiterInterviewerAndCandidateBoundaries() {
        String hrToken = mintToken("hr@company.com", "HR_MANAGER", 60_000);
        String recruiterToken = mintToken("recruiter@company.com", "RECRUITER", 60_000);
        String interviewerToken = mintToken("interviewer@company.com", "INTERVIEWER", 60_000);
        String candidateToken = mintToken("candidate@company.com", "CANDIDATE", 60_000);

        // HR cannot mutate /api/auth/users/**
        MockServerWebExchange hrDeleteUser = MockServerWebExchange.from(
                MockServerHttpRequest.delete("/api/auth/users/5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + hrToken).build());
        filter.filter(hrDeleteUser, ex -> Mono.empty()).block();
        assertThat(hrDeleteUser.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Recruiter can GET interviewers, but not GET /api/auth/users
        MockServerWebExchange recInterviewers = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/auth/users/interviewers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken).build());
        AtomicBoolean recAllowed = new AtomicBoolean(false);
        filter.filter(recInterviewers, ex -> {
            recAllowed.set(true);
            return Mono.empty();
        }).block();
        assertThat(recAllowed.get()).isTrue();

        // Interviewer cannot schedule interviews, but can submit feedback
        MockServerWebExchange intSchedule = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/interviews")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + interviewerToken).build());
        filter.filter(intSchedule, ex -> Mono.empty()).block();
        assertThat(intSchedule.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        MockServerWebExchange intFeedback = MockServerWebExchange.from(
                MockServerHttpRequest.put("/api/interviews/10/feedback")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + interviewerToken).build());
        AtomicBoolean fbAllowed = new AtomicBoolean(false);
        filter.filter(intFeedback, ex -> {
            fbAllowed.set(true);
            return Mono.empty();
        }).block();
        assertThat(fbAllowed.get()).isTrue();

        // Candidate cannot list all candidates
        MockServerWebExchange candList = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/candidates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + candidateToken).build());
        filter.filter(candList, ex -> Mono.empty()).block();
        assertThat(candList.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
