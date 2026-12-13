package com.eop.employee.feign;

/** Response of `POST /internal/users/new-hire` - see CONTRACTS.md §4.1. */
public record NewHireResult(Long userId, String tempPassword) {
}
