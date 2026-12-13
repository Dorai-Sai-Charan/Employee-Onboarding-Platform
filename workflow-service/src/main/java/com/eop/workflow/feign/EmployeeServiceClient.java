package com.eop.workflow.feign;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * CONTRACTS.md §4.2. Resilience4j circuit breaker/retry instance name defaults
 * to this client's `name` ("employee-service"), matching CONTRACTS.md §9.
 */
@FeignClient(name = "employee-service", path = "/internal/employees",
        fallback = EmployeeServiceClientFallback.class, configuration = InternalFeignConfig.class)
public interface EmployeeServiceClient {

    @GetMapping("/{employeeId}")
    EmployeeRef getEmployeeById(@PathVariable("employeeId") Long employeeId);

}
