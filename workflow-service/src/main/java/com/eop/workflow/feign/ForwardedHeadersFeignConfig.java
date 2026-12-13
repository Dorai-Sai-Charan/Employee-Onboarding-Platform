package com.eop.workflow.feign;

import feign.RequestInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Used only by EmployeeDirectoryClient, which calls employee-service's PUBLIC
 * (role-gated) /api/employees and /api/employees/managed endpoints - NOT the
 * /internal/** contract. Those endpoints are not covered by CONTRACTS.md §4.2's
 * internal Feign contract (it only defines a single-employee lookup), so
 * DashboardService needs this small, justified extra call to keep the existing
 * HR/IT/Manager dashboard "list employees" behavior working after the split.
 *
 * Rather than teaching employee-service's security config a synthetic SYSTEM
 * identity for these role-gated reads (which would require coordinating a
 * change in a service this agent doesn't own), this interceptor simply forwards
 * the ORIGINAL caller's own X-User- and X-Gateway-Secret headers from the live
 * inbound request. By the time DashboardService reaches this call the caller is
 * already known to be HR_ADMIN/IT (listAll) or MANAGER (listManaged), so
 * employee-service's existing @PreAuthorize checks on those endpoints are
 * satisfied exactly as they would be for a direct gateway-routed call.
 */
@Configuration
public class ForwardedHeadersFeignConfig {

    private static final String[] FORWARDED_HEADERS = {
            "X-Gateway-Secret", "X-User-Id", "X-User-Role", "X-User-Email", "X-User-Employee-Id"
    };

    @Bean
    public RequestInterceptor forwardGatewayHeadersInterceptor() {
        return template -> {
            if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
                return;
            }
            HttpServletRequest request = attrs.getRequest();
            for (String header : FORWARDED_HEADERS) {
                String value = request.getHeader(header);
                if (value != null) {
                    template.header(header, value);
                }
            }
        };
    }

}
