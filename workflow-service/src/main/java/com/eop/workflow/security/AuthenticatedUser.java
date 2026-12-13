package com.eop.workflow.security;

public record AuthenticatedUser(Long userId, String email, String role, Long employeeId) {

    public boolean hasEmployeeId() {
        return employeeId != null && employeeId > 0;
    }

}
