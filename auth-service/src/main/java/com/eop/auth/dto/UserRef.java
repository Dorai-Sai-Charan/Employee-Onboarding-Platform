package com.eop.auth.dto;

/** CONTRACTS.md §4.1 shape - returned by the /internal/users/** endpoints. */
public record UserRef(Long userId, String email, String role) {
}
