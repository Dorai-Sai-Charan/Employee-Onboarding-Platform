package com.eop.employee.security;

/** CONTRACTS.md §2 - keep this exact shape/name (duplicated per service, no shared library). */
public record AuthenticatedUser(Long userId, String email, String role, Long employeeId) {

    public boolean hasEmployeeId() {
        return employeeId != null && employeeId > 0;
    }

}
