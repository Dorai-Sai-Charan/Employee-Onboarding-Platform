package com.eop.auth.service;

import java.util.List;
import com.eop.auth.dto.NewHireResult;
import com.eop.auth.dto.UserCreateRequest;
import com.eop.auth.dto.UserResponse;
import com.eop.auth.entity.Role;
import com.eop.auth.entity.User;
import com.eop.auth.kafka.AuthEventProducer;
import com.eop.auth.repository.UserRepository;
import com.eop.auth.security.AuthenticatedUser;
import com.eop.auth.util.TempPasswordGenerator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthEventProducer authEventProducer;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                        AuthEventProducer authEventProducer) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authEventProducer = authEventProducer;
    }

    public UserResponse createUser(UserCreateRequest request, AuthenticatedUser actor) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("A user with this email already exists");
        }
        if (request.getRole() == Role.NEW_HIRE) {
            throw new IllegalArgumentException("New hire accounts are created via the employee creation flow");
        }

        String tempPassword = TempPasswordGenerator.generate();

        User user = new User();
        user.setEmail(request.getEmail());
        user.setPasswordHash(passwordEncoder.encode(tempPassword));
        user.setRole(request.getRole());
        user = userRepository.save(user);

        authEventProducer.publishUserCreated(actor.userId(), Role.valueOf(actor.role()), user.getEmail(), user.getRole());

        return UserResponse.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .role(user.getRole())
                .temporaryPassword(tempPassword)
                .build();
    }

    public List<User> findByRole(Role role) {
        return userRepository.findAll().stream()
                .filter(u -> u.getRole() == role)
                .toList();
    }

    /**
     * Backs POST /internal/users/new-hire (CONTRACTS.md §4.1), called by
     * employee-service when HR creates a new employee. This replaces what
     * used to be inline User creation in the monolith's
     * EmployeeService.createEmployee - auth-service now owns all User
     * creation, including NEW_HIRE accounts.
     */
    public NewHireResult createNewHire(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("A user with this email already exists");
        }

        String tempPassword = TempPasswordGenerator.generate();

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(tempPassword));
        user.setRole(Role.NEW_HIRE);
        user.setMustChangePassword(true);
        user = userRepository.save(user);

        return new NewHireResult(user.getUserId(), tempPassword);
    }

}
