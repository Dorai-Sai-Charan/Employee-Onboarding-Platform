package com.eop.gateway.ratelimit;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Per-user-per-endpoint rate limiting (Bucket4j, in-memory). Must run AFTER
 * {@link com.eop.gateway.auth.JwtAuthenticationFilter} (order -100) so X-User-Id is
 * already on the request, but still before routing - hence order -90.
 *
 * For the public allowlist (login/register/forgot-password) there is no X-User-Id yet,
 * so this filter is a no-op passthrough for those requests.
 */
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    private final ConcurrentHashMap<String, Bucket> bucketCache;
    private final Supplier<Bucket> newBucketSupplier;

    public RateLimitFilter(ConcurrentHashMap<String, Bucket> bucketCache, Supplier<Bucket> newBucketSupplier) {
        this.bucketCache = bucketCache;
        this.newBucketSupplier = newBucketSupplier;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String userId = request.getHeaders().getFirst("X-User-Id");
        if (userId == null) {
            return chain.filter(exchange);
        }

        String key = userId + ":" + request.getURI().getPath();
        Bucket bucket = bucketCache.computeIfAbsent(key, k -> newBucketSupplier.get());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return chain.filter(exchange);
        }
        return rateLimited(exchange);
    }

    private Mono<Void> rateLimited(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().add("X-Rate-Limit-Retry-After-Seconds", "60");
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"error\": \"Rate limit exceeded, retry later\"}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -90;
    }
}
