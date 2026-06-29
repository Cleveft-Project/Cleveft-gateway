package com.cleveft.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
        http
            .csrf(csrf -> csrf.disable()) // Disabling CSRF for stateless API gateway
            .authorizeExchange(exchanges -> exchanges
                .anyExchange().authenticated() // Requiring authentication for all routes
            )
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> {})); // Configuring as an OAuth2 Resource Server

        return http.build();
    }
}