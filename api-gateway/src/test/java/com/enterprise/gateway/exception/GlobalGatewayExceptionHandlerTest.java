package com.enterprise.gateway.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.net.ConnectException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalGatewayExceptionHandlerTest {

    private final GlobalGatewayExceptionHandler handler = new GlobalGatewayExceptionHandler();

    @Test
    void connectExceptionReturns503ServiceUnavailable() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/jobs").build());
        handler.handle(exchange, new ConnectException("Connection refused")).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
