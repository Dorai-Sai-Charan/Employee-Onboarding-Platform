package com.eop.employee.dto;

import java.util.List;

/**
 * Simple reporting-chain walk (not org-wide): level 0 is the employee itself,
 * each subsequent level is the manager of the previous level, resolved via
 * AuthServiceClient. Stops once a manager has no Employee record of their
 * own (managers in this system are typically Users only, not Employees).
 */
public record EmployeeHierarchyResponse(List<HierarchyEntry> chain) {

    public record HierarchyEntry(int level, String fullName, String email, String role) {
    }

}
