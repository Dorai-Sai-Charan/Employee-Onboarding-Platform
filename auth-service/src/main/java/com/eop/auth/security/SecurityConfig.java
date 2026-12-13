package com.eop.auth.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final GatewayHeaderAuthFilter gatewayHeaderAuthFilter;

    public SecurityConfig(GatewayHeaderAuthFilter gatewayHeaderAuthFilter) {
        this.gatewayHeaderAuthFilter = gatewayHeaderAuthFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                // CORS is handled once, centrally, by the gateway's globalcors config
                // (api-gateway/application.yml) - every browser request reaches this
                // service through the gateway, never directly. Configuring CORS here
                // too would make the gateway's and this service's headers both land
                // on the proxied response, duplicating Access-Control-Allow-Origin
                // and friends - browsers reject a response with a duplicated ACAO
                // header outright, so the client never even sees the JSON error body.
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Deliberately NOT a "/api/auth/**" wildcard - that would also make
                        // /api/auth/change-password public, which must stay authenticated.
                        .requestMatchers("/api/auth/login", "/api/auth/register", "/api/auth/forgot-password",
                                // Internal service-to-service endpoints gate themselves on
                                // X-Gateway-Secret inside InternalUserController, not roles
                                // (CONTRACTS.md §4) - never reachable through the gateway anyway.
                                "/internal/**",
                                "/actuator/**",
                                "/v3/api-docs/**", "/swagger-ui/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        // Without these, Spring Security's default falls back to
                        // Http403ForbiddenEntryPoint for BOTH cases - meaning a
                        // request with no token at all also gets 403, not the more
                        // correct 401. Keep the two distinct: 401 = not authenticated,
                        // 403 = authenticated but not permitted (@PreAuthorize).
                        .authenticationEntryPoint(unauthorizedEntryPoint())
                        .accessDeniedHandler(forbiddenHandler()))
                .addFilterBefore(gatewayHeaderAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public AuthenticationEntryPoint unauthorizedEntryPoint() {
        // Writing directly (not response.sendError()) is deliberate: sendError()
        // triggers a container forward to /error, which runs back through this
        // same filter chain as an ERROR dispatch. OncePerRequestFilter skips
        // error dispatches by default, so the auth filter wouldn't re-run on that
        // second pass, the SecurityContext would look unauthenticated again, and
        // this entry point would fire a SECOND time - clobbering a 403 that was
        // correctly set moments earlier by forbiddenHandler with a wrong 401.
        return (request, response, authException) -> writeJsonError(response, 401, "Missing or invalid authentication token");
    }

    @Bean
    public AccessDeniedHandler forbiddenHandler() {
        return (request, response, accessDeniedException) -> writeJsonError(response, 403, "You do not have access to this resource");
    }

    private void writeJsonError(jakarta.servlet.http.HttpServletResponse response, int status, String message) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":" + status + ",\"error\":\"" + message + "\"}");
    }

}
