package com.eop.gateway.auth;

/**
 * Identity extracted from a validated JWT. Per CONTRACTS.md §2, this exact shape/name
 * is duplicated (not shared as a library) in every service that needs it.
 */
public record AuthenticatedUser(Long userId, String email, String role, Long employeeId) {
    public boolean hasEmployeeId() {
        return employeeId != null && employeeId > 0;
    }
}
