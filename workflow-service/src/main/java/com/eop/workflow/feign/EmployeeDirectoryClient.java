package com.eop.workflow.feign;

import java.util.List;
import com.eop.workflow.dto.EmployeeResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * See ForwardedHeadersFeignConfig for why this exists as a SEPARATE client from
 * EmployeeServiceClient: it targets employee-service's public, role-gated
 * /api/employees and /api/employees/managed endpoints (not /internal/**), which
 * is a minor, justified addition beyond the pinned internal contract needed to
 * keep DashboardService's existing HR/IT/Manager "list employees" behavior
 * working post-split. `contextId` distinguishes this bean from
 * EmployeeServiceClient even though both target the same Eureka application
 * name ("employee-service").
 */
@FeignClient(name = "employee-service", contextId = "employeeDirectoryClient",
        configuration = ForwardedHeadersFeignConfig.class)
public interface EmployeeDirectoryClient {

    @GetMapping("/api/employees")
    List<EmployeeResponse> listAll();

    @GetMapping("/api/employees/managed")
    List<EmployeeResponse> listManaged();

    // Added after end-to-end testing surfaced a real regression: auth-service
    // can no longer resolve employeeId into the JWT post-split (it lost access
    // to the employees table - see AuthService's comments on this), so
    // AuthenticatedUser.hasEmployeeId() is always false now and the old
    // "look up by actor.employeeId()" approach for a NEW_HIRE's own dashboard
    // silently 404s for every new hire. employee-service's own
    // GET /api/employees/me already resolves "my employee record" purely from
    // the caller's userId (no employeeId needed) - reuse it here instead of
    // introducing a new auth-service<->employee-service coupling.
    @GetMapping("/api/employees/me")
    EmployeeResponse getOwn();

}
