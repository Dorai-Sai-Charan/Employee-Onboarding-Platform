package com.eop.workflow.entity;

/**
 * Not owned by this service (employee-service owns the `employees` table), but
 * needed here purely as the value type for EmployeeResponse.status when this
 * service relays employee-service's dashboard-listing responses verbatim.
 */
public enum EmployeeStatus {
    NOT_STARTED,
    IN_PROGRESS,
    COMPLETED
}
