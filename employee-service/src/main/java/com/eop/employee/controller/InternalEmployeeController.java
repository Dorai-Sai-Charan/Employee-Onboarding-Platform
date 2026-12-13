package com.eop.employee.controller;

import com.eop.employee.dto.EmployeeResponse;
import com.eop.employee.service.EmployeeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CONTRACTS.md §4.2 - called by workflow-service's EmployeeServiceClient.
 * Never routed through the gateway (no route predicate matches /internal/**);
 * gated purely on X-Gateway-Secret by GatewayHeaderAuthFilter + SecurityConfig's
 * permitAll("/internal/**"), not by @PreAuthorize role checks.
 */
@RestController
@RequestMapping("/internal/employees")
public class InternalEmployeeController {

    private final EmployeeService employeeService;

    public InternalEmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping("/{employeeId}")
    public EmployeeResponse getById(@PathVariable("employeeId") Long employeeId) {
        return employeeService.getById(employeeId);
    }

}
