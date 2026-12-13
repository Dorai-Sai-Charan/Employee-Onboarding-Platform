package com.eop.employee.feign;

import java.util.List;
import java.util.Map;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Exact interface from CONTRACTS.md §4.1. Note: @TimeLimiter is deliberately
 * NOT applied here - resilience4j's annotation-based TimeLimiter aspect only
 * supports methods returning CompletableFuture/reactive types, and this is a
 * synchronous Feign client; the equivalent protection instead comes from
 * Feign's own connect/read timeouts (application.yml) plus the CircuitBreaker
 * below. @CircuitBreaker/@Retry use the "auth-service" instance name so they
 * line up with the Feign client's own name= (and with CONTRACTS.md §9).
 */
@FeignClient(name = "auth-service", path = "/internal/users",
        fallback = AuthServiceClientFallback.class, configuration = FeignInternalHeaderConfig.class)
public interface AuthServiceClient {

    @GetMapping("/{userId}")
    @CircuitBreaker(name = "auth-service")
    @Retry(name = "auth-service")
    UserRef getUserById(@PathVariable("userId") Long userId);

    @GetMapping
    @CircuitBreaker(name = "auth-service")
    @Retry(name = "auth-service")
    List<UserRef> listByRole(@RequestParam("role") String role);

    @PostMapping("/new-hire")
    @CircuitBreaker(name = "auth-service")
    NewHireResult createNewHire(@RequestBody Map<String, String> body);

}
