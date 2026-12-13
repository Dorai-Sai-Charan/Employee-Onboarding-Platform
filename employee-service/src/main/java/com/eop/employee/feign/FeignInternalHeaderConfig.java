package com.eop.employee.feign;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

/**
 * Per CONTRACTS.md §4: internal service-to-service Feign calls authenticate
 * via the shared X-Gateway-Secret plus a synthetic "the platform, not a
 * specific user" identity (X-User-Id: 0 / X-User-Role: SYSTEM) - NOT by
 * forwarding the original caller's own headers. This is passed to
 * @FeignClient(configuration = ...) rather than annotated @Configuration, so
 * it stays scoped to AuthServiceClient instead of leaking into the main
 * application context (which happens to only have one Feign client anyway,
 * but this is the documented Spring Cloud OpenFeign convention).
 */
public class FeignInternalHeaderConfig {

    @Value("${gateway.internal-secret}")
    private String internalSecret;

    @Bean
    public RequestInterceptor internalSecretRequestInterceptor() {
        return requestTemplate -> {
            requestTemplate.header("X-Gateway-Secret", internalSecret);
            requestTemplate.header("X-User-Id", "0");
            requestTemplate.header("X-User-Role", "SYSTEM");
        };
    }

}
