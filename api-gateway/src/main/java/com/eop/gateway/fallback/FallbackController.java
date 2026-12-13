package com.eop.gateway.fallback;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Local fallback target for each route's CircuitBreaker filter (CONTRACTS.md §9 names:
 * authServiceCB, employeeServiceCB, workflowServiceCB, auditServiceCB). Matches any HTTP
 * method since Spring Cloud Gateway's fallbackUri forward preserves the original request's
 * method.
 */
@RestController
public class FallbackController {

    @RequestMapping("/fallback/{service}")
    public Mono<ResponseEntity<Map<String, String>>> fallback(@PathVariable String service) {
        return Mono.just(ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", service + " is temporarily unavailable")));
    }
}
