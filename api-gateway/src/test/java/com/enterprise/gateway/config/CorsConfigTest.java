package com.enterprise.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.cors.reactive.CorsWebFilter;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class CorsConfigTest {

    @Autowired
    private CorsWebFilter corsWebFilter;

    @Test
    void allowsConfigured5173And5174OriginsForAuthPost() {
        for (String origin : new String[]{"http://localhost:5173", "http://localhost:5174"}) {
            MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.post("http://localhost:8080/api/auth/login")
                            .header(HttpHeaders.ORIGIN, origin)
                            .build());
            corsWebFilter.filter(exchange, ex -> Mono.empty()).block();
            assertThat(exchange.getResponse().getStatusCode()).isNotEqualTo(HttpStatus.FORBIDDEN);
            assertThat(exchange.getResponse().getHeaders().getAccessControlAllowOrigin()).isEqualTo(origin);
        }
    }

    @Test
    void rejectsDisallowedOriginWith403() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("http://localhost:8080/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example.com")
                        .build());
        corsWebFilter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
