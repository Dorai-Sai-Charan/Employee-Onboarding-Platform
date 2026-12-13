package com.eop.employee.feign;

/** Mirrors auth-service's `/internal/users/*` response shape exactly - see CONTRACTS.md §4.1. */
public record UserRef(Long userId, String email, String role) {
}
