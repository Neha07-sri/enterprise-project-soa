package com.enterprise.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class RestTemplateConfig {

    @Value("${internal.service.key:${jwt.secret:}}")
    private String internalServiceKey;

    @Bean
    @LoadBalanced
    public RestTemplate loadBalancedRestTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(5))
                .setReadTimeout(Duration.ofSeconds(10))
                .additionalInterceptors((request, body, execution) -> {
                    if (internalServiceKey != null && !internalServiceKey.isBlank()) {
                        request.getHeaders().set("X-Internal-Service-Key", internalServiceKey);
                    }
                    return execution.execute(request, body);
                })
                .build();
    }
}
