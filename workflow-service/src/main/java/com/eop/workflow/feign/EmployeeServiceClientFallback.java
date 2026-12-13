package com.eop.workflow.feign;

import com.eop.workflow.exception.ResourceNotFoundException;
import org.springframework.stereotype.Component;

/**
 * CONTRACTS.md §4.2: "fail fast" for write paths - task/approval/access-request
 * creation legitimately cannot proceed without confirming the employee exists,
 * so this throws rather than fabricating a fake employee (unlike the read-
 * oriented fallback pattern used elsewhere in the plan).
 */
@Component
public class EmployeeServiceClientFallback implements EmployeeServiceClient {

    @Override
    public EmployeeRef getEmployeeById(Long employeeId) {
        throw new ResourceNotFoundException("Employee service unavailable");
    }

}
