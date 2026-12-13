package com.eop.gateway.auth;

import java.nio.charset.StandardCharsets;
import java.util.List;

import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Platform-wide JWT gate. Runs as a GlobalFilter (not a per-route
 * AbstractGatewayFilterFactory) so it applies to every route except the public
 * allowlist below, per CONTRACTS.md §5. Must run before routing (hence the very
 * negative {@link #getOrder()}) and before {@link com.eop.gateway.ratelimit.RateLimitFilter},
 * which needs the X-User-Id header this filter injects.
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    /** Exact method+path matches that bypass authentication entirely - CONTRACTS.md §5. */
    private static final List<PublicRoute> PUBLIC_ROUTES = List.of(
            new PublicRoute(HttpMethod.POST, "/api/auth/login"),
            new PublicRoute(HttpMethod.POST, "/api/auth/register"),
            new PublicRoute(HttpMethod.POST, "/api/auth/forgot-password")
    );

    private final JwtTokenProvider jwtTokenProvider;
    private final String gatewayInternalSecret;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider,
                                    @Value("${gateway.internal-secret}") String gatewayInternalSecret) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.gatewayInternalSecret = gatewayInternalSecret;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        if (isPublicRoute(request)) {
            return chain.filter(exchange);
        }

        String authHeader = request.getHeaders().getFirst(org.springframework.http.HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return unauthorized(exchange, "Missing or invalid Authorization header");
        }

        String token = authHeader.substring(7);
        try {
            var claims = jwtTokenProvider.parseClaims(token);
            AuthenticatedUser user = jwtTokenProvider.toAuthenticatedUser(claims);

            ServerHttpRequest mutatedRequest = request.mutate()
                    .header("X-User-Id", String.valueOf(user.userId()))
                    .header("X-User-Role", user.role())
                    .header("X-User-Email", user.email())
                    .header("X-User-Employee-Id", String.valueOf(user.employeeId()))
                    .header("X-Gateway-Secret", gatewayInternalSecret)
                    .build();

            return chain.filter(exchange.mutate().request(mutatedRequest).build());
        } catch (JwtException | IllegalArgumentException ex) {
            return unauthorized(exchange, ex.getMessage());
        }
    }

    private boolean isPublicRoute(ServerHttpRequest request) {
        HttpMethod method = request.getMethod();
        String path = request.getURI().getPath();
        for (PublicRoute route : PUBLIC_ROUTES) {
            if (route.method().equals(method) && route.path().equals(path)) {
                return true;
            }
        }
        return false;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String reason) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String body = "{\"error\": \"Unauthorized: " + escape(reason) + "\"}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private String escape(String value) {
        if (value == null) {
            return "invalid token";
        }
        return value.replace("\"", "'");
    }

    @Override
    public int getOrder() {
        return -100;
    }

    private record PublicRoute(HttpMethod method, String path) {
    }
}
