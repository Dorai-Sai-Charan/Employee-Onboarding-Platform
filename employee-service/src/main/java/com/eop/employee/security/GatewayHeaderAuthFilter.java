package com.eop.employee.security;

import java.io.IOException;
import java.util.List;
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
 * Trusts X-User-* headers set by the gateway (or, for /internal/** calls, by
 * another service's Feign RequestInterceptor) - no JWT parsing anywhere in
 * this service. Per CONTRACTS.md §2:
 *   1. Missing/wrong X-Gateway-Secret -> 401, UNLESS the path is exempt
 *      (actuator/swagger - this service has no public user-facing routes,
 *      /internal/** included, since that's exactly what the secret gates).
 *   2. Secret correct + X-User-Id present -> build the authenticated
 *      principal directly from headers.
 *   3. Secret correct but no X-User-* -> continue unauthenticated (not
 *      applicable to this service today, but kept for parity with the
 *      shared pattern other services use).
 */
@Component
public class GatewayHeaderAuthFilter extends OncePerRequestFilter {

    private static final List<String> SECRET_EXEMPT_PREFIXES = List.of(
            "/actuator", "/v3/api-docs", "/swagger-ui");

    private final String internalSecret;

    public GatewayHeaderAuthFilter(@Value("${gateway.internal-secret}") String internalSecret) {
        this.internalSecret = internalSecret;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (isExempt(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String secret = request.getHeader("X-Gateway-Secret");
        if (secret == null || !secret.equals(internalSecret)) {
            writeJsonError(response, 401, "Missing or invalid authentication token");
            return;
        }

        String userIdHeader = request.getHeader("X-User-Id");
        if (userIdHeader != null) {
            try {
                Long userId = Long.valueOf(userIdHeader);
                String role = request.getHeader("X-User-Role");
                String email = request.getHeader("X-User-Email");
                String employeeIdHeader = request.getHeader("X-User-Employee-Id");
                Long employeeId = (employeeIdHeader != null && !employeeIdHeader.isBlank())
                        ? Long.valueOf(employeeIdHeader) : null;

                AuthenticatedUser principal = new AuthenticatedUser(userId, email, role, employeeId);
                var authToken = new UsernamePasswordAuthenticationToken(
                        principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                SecurityContextHolder.getContext().setAuthentication(authToken);
            } catch (NumberFormatException ex) {
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isExempt(String path) {
        return SECRET_EXEMPT_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private void writeJsonError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":" + status + ",\"error\":\"" + message + "\"}");
    }

}
