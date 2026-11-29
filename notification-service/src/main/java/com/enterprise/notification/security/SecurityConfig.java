package com.enterprise.notification.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.LocalDateTime;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final NotificationAuthFilter notificationAuthFilter;

    public SecurityConfig(NotificationAuthFilter notificationAuthFilter) {
        this.notificationAuthFilter = notificationAuthFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getWriter().write(String.format(
                            "{\"timestamp\":\"%s\",\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Authentication required: missing or invalid JWT token\"}",
                            LocalDateTime.now()));
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getWriter().write(String.format(
                            "{\"timestamp\":\"%s\",\"status\":403,\"error\":\"Forbidden\",\"message\":\"Access Denied: insufficient permissions\"}",
                            LocalDateTime.now()));
                })
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/notifications/**").hasAnyRole("INTERNAL_SERVICE", "ADMIN", "HR", "HR_MANAGER", "RECRUITER", "INTERVIEWER")
                .requestMatchers(HttpMethod.PUT, "/api/notifications/*/read").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/notifications/**").hasAnyRole("ADMIN", "HR", "HR_MANAGER", "RECRUITER", "INTERVIEWER")
                .requestMatchers(HttpMethod.DELETE, "/api/notifications/**").hasAnyRole("ADMIN", "HR", "HR_MANAGER", "RECRUITER", "INTERVIEWER")
                .requestMatchers(HttpMethod.GET, "/api/notifications/**").authenticated()
                .anyRequest().authenticated()
            )
            .addFilterBefore(notificationAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
