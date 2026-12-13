package com.eop.workflow.feign;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Used by Feign clients hitting the OTHER services' /internal/** endpoints
 * (auth-service, employee-service). Per CONTRACTS.md §4, these calls are
 * "the platform, not a specific user" - so rather than forwarding whatever
 * role happened to make the original inbound request (which may not even
 * exist, e.g. ReminderScheduler runs on a timer with no HTTP request in
 * flight), this sets the shared gateway secret plus a synthetic SYSTEM
 * identity. Each service's /internal/** endpoints are gated only on the
 * secret being correct, so the synthetic identity is never actually checked
 * for authorization - it's just present for consistent logging/auditing.
 */
@Configuration
public class InternalFeignConfig {

    @Value("${gateway.internal-secret}")
    private String internalSecret;

    @Bean
    public RequestInterceptor internalCallHeadersInterceptor() {
        return template -> {
            template.header("X-Gateway-Secret", internalSecret);
            template.header("X-User-Id", "0");
            template.header("X-User-Role", "SYSTEM");
        };
    }

}
