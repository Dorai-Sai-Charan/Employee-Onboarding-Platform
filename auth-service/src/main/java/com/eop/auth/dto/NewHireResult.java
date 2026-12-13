package com.eop.auth.dto;

/** CONTRACTS.md §4.1 shape - returned by POST /internal/users/new-hire. */
public record NewHireResult(Long userId, String tempPassword) {
}
