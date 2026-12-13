package com.eop.auth.config;

import com.eop.auth.entity.Role;
import com.eop.auth.entity.User;
import com.eop.auth.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds only the 4 demo LOGIN accounts (HR_ADMIN/MANAGER/IT/NEW_HIRE) - auth-service
 * owns `users`, nothing else. Unlike the pre-split monolith's DataSeeder, this
 * does NOT create a demo Employee row: that table now belongs to
 * employee-service. employee-service seeds its own demo Employee independently
 * (typically linking to this same seeded NEW_HIRE user by the well-known seed
 * order below - admin, manager, it, new-hire - which on a fresh DB yields
 * user_id 1/2/3/4 via AUTO_INCREMENT). Services seed independently and do not
 * coordinate at startup; a mismatch here would be benign in dev (each service
 * only touches the tables it owns) and is expected/acceptable per the plan.
 */
@Slf4j
@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;
    private final String adminEmail;
    private final String adminPassword;
    private final String managerEmail;
    private final String managerPassword;
    private final String itEmail;
    private final String itPassword;
    private final String newHireEmail;
    private final String newHirePassword;

    public DataSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       @Value("${eop.seed.enabled}") boolean enabled,
                       @Value("${eop.seed.admin-email}") String adminEmail,
                       @Value("${eop.seed.admin-password}") String adminPassword,
                       @Value("${eop.seed.manager-email}") String managerEmail,
                       @Value("${eop.seed.manager-password}") String managerPassword,
                       @Value("${eop.seed.it-email}") String itEmail,
                       @Value("${eop.seed.it-password}") String itPassword,
                       @Value("${eop.seed.new-hire-email}") String newHireEmail,
                       @Value("${eop.seed.new-hire-password}") String newHirePassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.managerEmail = managerEmail;
        this.managerPassword = managerPassword;
        this.itEmail = itEmail;
        this.itPassword = itPassword;
        this.newHireEmail = newHireEmail;
        this.newHirePassword = newHirePassword;
    }

    @Override
    public void run(String... args) {
        if (!enabled || userRepository.count() > 0) {
            return;
        }

        seedUser(adminEmail, adminPassword, Role.HR_ADMIN);
        seedUser(managerEmail, managerPassword, Role.MANAGER);
        seedUser(itEmail, itPassword, Role.IT);
        seedUser(newHireEmail, newHirePassword, Role.NEW_HIRE);

        log.info("========================================================");
        log.info(" EOP seed accounts created (dev only, change in prod!):");
        log.info("   HR/Admin -> {} / {}", adminEmail, adminPassword);
        log.info("   Manager  -> {} / {}", managerEmail, managerPassword);
        log.info("   IT       -> {} / {}", itEmail, itPassword);
        log.info("   New Hire -> {} / {}", newHireEmail, newHirePassword);
        log.info("========================================================");
    }

    private User seedUser(String email, String rawPassword, Role role) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        return userRepository.save(user);
    }

}
