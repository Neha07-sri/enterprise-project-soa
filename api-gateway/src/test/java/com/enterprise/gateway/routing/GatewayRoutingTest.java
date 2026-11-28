package com.enterprise.gateway.routing;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.config.GatewayProperties;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class GatewayRoutingTest {

    @Autowired
    private GatewayProperties gatewayProperties;

    @Test
    void allSevenEurekaLoadBalancedRoutesAndPredicatesAreConfigured() {
        Map<String, String> urisByRouteId = gatewayProperties.getRoutes().stream()
                .collect(Collectors.toMap(RouteDefinition::getId, r -> r.getUri().toString()));

        assertThat(urisByRouteId)
                .containsEntry("auth-service", "lb://AUTH-SERVICE")
                .containsEntry("candidate-service", "lb://CANDIDATE-SERVICE")
                .containsEntry("job-service", "lb://JOB-SERVICE")
                .containsEntry("application-service", "lb://APPLICATION-SERVICE")
                .containsEntry("pipeline-service", "lb://PIPELINE-SERVICE")
                .containsEntry("interview-service", "lb://INTERVIEW-SERVICE")
                .containsEntry("notification-service", "lb://NOTIFICATION-SERVICE");

        Map<String, String> pathsByRouteId = gatewayProperties.getRoutes().stream()
                .collect(Collectors.toMap(
                        RouteDefinition::getId,
                        r -> r.getPredicates().get(0).getArgs().values().iterator().next()
                ));

        assertThat(pathsByRouteId)
                .containsEntry("auth-service", "/api/auth/**")
                .containsEntry("candidate-service", "/api/candidates/**")
                .containsEntry("job-service", "/api/jobs/**")
                .containsEntry("application-service", "/api/applications/**")
                .containsEntry("pipeline-service", "/api/pipeline/**")
                .containsEntry("interview-service", "/api/interviews/**")
                .containsEntry("notification-service", "/api/notifications/**");
    }
}
