package com.eop.auth.security;

import java.io.IOException;
import java.util.List;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Replaces the old self-JWT-parsing JwtAuthFilter. Per CONTRACTS.md §2, the
 * gateway is now the only thing that validates the real JWT; it forwards
 * X-User-Id/X-User-Role/X-User-Email/X-User-Employee-Id plus X-Gateway-Secret
 * on every request it routes. This filter:
 *   1. Rejects with 401 if X-Gateway-Secret is missing/wrong, unless the path
 *      is one of this service's public paths (login/register/forgot-password)
 *      or an /internal/** path (those gate themselves, see below).
 *   2. If the secret is correct and X-User-Id is present, builds the
 *      AuthenticatedUser principal directly from headers - no JWT parsing.
 *   3. If the secret is correct but X-User-* headers are absent (an
 *      intentionally-public route forwarded unauthenticated), continues with
 *      no authentication; SecurityConfig's permitAll() list handles the rest.
 */
@Component
public class GatewayHeaderAuthFilter extends OncePerRequestFilter {

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/auth/login", "/api/auth/register", "/api/auth/forgot-password"
    );

    // Paths SecurityConfig also permitAll()s. Those permits are meaningless if
    // this filter (which runs before the authorization decision, via
    // addFilterBefore) still 401s them first for lacking X-Gateway-Secret -
    // health checks, Eureka's own probe, and Swagger must be reachable without
    // going through the gateway. /internal/** is handled separately below
    // since it gates on the secret itself rather than being unauthenticated.
    private static final List<String> UNGATED_PREFIXES = List.of(
            "/actuator", "/v3/api-docs", "/swagger-ui"
    );

    private final String gatewaySecret;

    public GatewayHeaderAuthFilter(@Value("${gateway.internal-secret}") String gatewaySecret) {
        this.gatewaySecret = gatewaySecret;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();

        // /internal/** endpoints (CONTRACTS.md §4) check X-Gateway-Secret
        // themselves inside InternalUserController, not via Spring Security
        // roles - never routed through the gateway's route table anyway.
        if (path.startsWith("/internal/")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Actuator/Swagger: permitAll in SecurityConfig, so this filter must not
        // gate them on X-Gateway-Secret either, or that permitAll is dead code.
        if (UNGATED_PREFIXES.stream().anyMatch(path::startsWith)) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean secretOk = gatewaySecret.equals(request.getHeader("X-Gateway-Secret"));

        if (!secretOk && !PUBLIC_PATHS.contains(path)) {
            writeJsonError(response, 401, "Missing or invalid authentication token");
            return;
        }

        if (secretOk) {
            String userIdHeader = request.getHeader("X-User-Id");
            if (userIdHeader != null && !userIdHeader.isBlank()) {
                try {
                    Long userId = Long.valueOf(userIdHeader);
                    String role = request.getHeader("X-User-Role");
                    String email = request.getHeader("X-User-Email");
                    String employeeIdHeader = request.getHeader("X-User-Employee-Id");
                    Long employeeId = (employeeIdHeader == null || employeeIdHeader.isBlank())
                            ? null : Long.valueOf(employeeIdHeader);

                    AuthenticatedUser principal = new AuthenticatedUser(userId, email, role, employeeId);
                    var authToken = new UsernamePasswordAuthenticationToken(
                            principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                } catch (NumberFormatException ex) {
                    SecurityContextHolder.clearContext();
                }
            }
            // else: secret correct but no X-User-* headers - an intentionally
            // public route (e.g. login) forwarded unauthenticated. Fall through
            // with no authentication set.
        }

        filterChain.doFilter(request, response);
    }

    private void writeJsonError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":" + status + ",\"error\":\"" + message + "\"}");
    }

}
