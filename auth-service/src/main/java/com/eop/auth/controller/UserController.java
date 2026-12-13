package com.eop.auth.controller;

import java.util.List;
import com.eop.auth.dto.UserCreateRequest;
import com.eop.auth.dto.UserResponse;
import com.eop.auth.entity.Role;
import com.eop.auth.entity.User;
import com.eop.auth.security.AuthenticatedUser;
import com.eop.auth.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** HR/Admin uses this to provision Manager/IT/HR_Admin login accounts. New Hire accounts are created via /api/employees instead. */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('HR_ADMIN')")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody UserCreateRequest request,
                                                     @AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createUser(request, actor));
    }

    /** Used by the "New Employee" form to populate the manager picker. */
    @GetMapping
    public List<UserResponse> listByRole(@RequestParam("role") Role role) {
        List<User> users = userService.findByRole(role);
        return users.stream()
                .map(u -> UserResponse.builder().userId(u.getUserId()).email(u.getEmail()).role(u.getRole()).build())
                .toList();
    }

}
