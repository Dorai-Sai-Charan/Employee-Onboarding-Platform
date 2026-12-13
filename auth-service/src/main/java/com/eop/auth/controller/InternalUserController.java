package com.eop.auth.controller;

import java.util.List;
import java.util.Map;
import com.eop.auth.dto.NewHireResult;
import com.eop.auth.dto.UserRef;
import com.eop.auth.entity.Role;
import com.eop.auth.entity.User;
import com.eop.auth.repository.UserRepository;
import com.eop.auth.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service only (CONTRACTS.md §4.1), called by employee-service and
 * workflow-service - never routed through the gateway's route table (§5).
 * Gated purely on the shared X-Gateway-Secret header, not Spring Security
 * roles - see SecurityConfig's /internal/** permitAll().
 */
@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

    private final UserService userService;
    private final UserRepository userRepository;
    private final String gatewaySecret;

    public InternalUserController(UserService userService, UserRepository userRepository,
                                   @Value("${gateway.internal-secret}") String gatewaySecret) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.gatewaySecret = gatewaySecret;
    }

    @GetMapping("/{userId}")
    public ResponseEntity<?> getUserById(@PathVariable Long userId, HttpServletRequest request) {
        if (!isAuthorized(request)) {
            return forbidden();
        }
        return userRepository.findById(userId)
                .map(u -> ResponseEntity.ok(toRef(u)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<?> listByRole(@RequestParam("role") Role role, HttpServletRequest request) {
        if (!isAuthorized(request)) {
            return forbidden();
        }
        List<UserRef> refs = userService.findByRole(role).stream().map(this::toRef).toList();
        return ResponseEntity.ok(refs);
    }

    @PostMapping("/new-hire")
    public ResponseEntity<?> createNewHire(@RequestBody Map<String, String> body, HttpServletRequest request) {
        if (!isAuthorized(request)) {
            return forbidden();
        }
        try {
            NewHireResult result = userService.createNewHire(body.get("email"));
            return ResponseEntity.status(HttpStatus.CREATED).body(result);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
        }
    }

    private UserRef toRef(User u) {
        return new UserRef(u.getUserId(), u.getEmail(), u.getRole().name());
    }

    private boolean isAuthorized(HttpServletRequest request) {
        return gatewaySecret.equals(request.getHeader("X-Gateway-Secret"));
    }

    private ResponseEntity<Map<String, String>> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Missing or invalid gateway secret"));
    }

}
