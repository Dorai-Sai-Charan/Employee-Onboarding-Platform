package com.eop.workflow.security;

import java.io.IOException;
import java.util.List;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Replaces the monolith's self-JWT-parsing filter. The gateway is the only
 * component that validates the real JWT (CONTRACTS.md §2); every downstream
 * service (this one included) trusts X-User- and X-Gateway-Secret headers instead.
 *
 * No path on this service is public - every controller endpoint here required
 * authentication in the monolith too - so a missing/incorrect secret is always
 * rejected, EXCEPT /actuator/** (health checks polled by
 * scripts/start-all-services.ps1 and Eureka, must stay reachable with no
 * secret). SecurityConfig's permitAll() on /actuator/health alone is not
 * enough to achieve that: this filter runs via addFilterBefore, i.e. before
 * Spring Security's own authorization decision, so it must exempt that prefix
 * itself or its 401 fires first regardless of what SecurityConfig permits.
 */
public class GatewayHeaderAuthFilter extends OncePerRequestFilter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String internalSecret;

    public GatewayHeaderAuthFilter(String internalSecret) {
        this.internalSecret = internalSecret;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (request.getRequestURI().startsWith("/actuator")) {
            filterChain.doFilter(request, response);
            return;
        }

        String secret = request.getHeader("X-Gateway-Secret");
        if (secret == null || !secret.equals(internalSecret)) {
            writeUnauthorized(response);
            return;
        }

        String userIdHeader = request.getHeader("X-User-Id");
        if (userIdHeader != null) {
            try {
                Long userId = Long.valueOf(userIdHeader);
                String email = request.getHeader("X-User-Email");
                String role = request.getHeader("X-User-Role");
                String employeeIdHeader = request.getHeader("X-User-Employee-Id");
                Long employeeId = (employeeIdHeader == null || employeeIdHeader.isBlank())
                        ? null : Long.valueOf(employeeIdHeader);

                AuthenticatedUser principal = new AuthenticatedUser(userId, email, role, employeeId);
                var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));
                var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (NumberFormatException ignored) {
                // malformed identity headers behind a valid gateway secret - proceed
                // unauthenticated rather than failing the request outright.
            }
        }

        filterChain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(MAPPER.writeValueAsString(
                java.util.Map.of("status", 401, "error", "Missing or invalid authentication token")));
    }

}
