package com.eop.workflow.feign;

/**
 * CONTRACTS.md §4.2 - identical field set to today's EmployeeResponse.
 * NOTE: `managerName` actually carries the manager's EMAIL address, not a
 * display name - this reproduces a pre-existing quirk in the monolith's
 * EmployeeService.toResponse() (`.managerName(employee.getManagerUser().getEmail())`),
 * which ReminderScheduler here relies on for manager email lookups.
 */
public record EmployeeRef(
        Long employeeId,
        String fullName,
        String email,
        String department,
        Long managerUserId,
        String managerName,
        String status,
        int profileCompletionPct,
        int taskCompletionPct,
        int approvalCompletionPct,
        int accessCompletionPct
) {
}
