package com.eop.workflow.dto;

import com.eop.workflow.entity.EmployeeStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Identical field set to employee-service's EmployeeResponse (CONTRACTS.md
 * §4.2 / §6). Needed here only as the deserialization target for
 * EmployeeDirectoryClient's public /api/employees, /api/employees/managed
 * calls and as DashboardSummaryResponse's employees list element type -
 * DashboardService never constructs these itself except for the NEW_HIRE
 * self-summary branch (mapped from EmployeeRef).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeResponse {

    private Long employeeId;
    private String fullName;
    private String email;
    private String department;
    private Long managerUserId;
    private String managerName;
    private EmployeeStatus status;
    private int profileCompletionPct;
    private int taskCompletionPct;
    private int approvalCompletionPct;
    private int accessCompletionPct;

}
