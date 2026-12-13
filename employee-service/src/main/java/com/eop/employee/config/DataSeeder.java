package com.eop.employee.config;

import java.util.List;
import com.eop.employee.entity.Employee;
import com.eop.employee.entity.EmployeeStatus;
import com.eop.employee.feign.AuthServiceClient;
import com.eop.employee.feign.UserRef;
import com.eop.employee.repository.EmployeeRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds the ONE demo Employee row for the demo NEW_HIRE account. auth-service
 * seeds its User rows independently (this service has no direct DB access to
 * the `users` table), so the only way to find the demo new-hire's/manager's
 * userId here is to ask auth-service for them via AuthServiceClient. Guarded
 * defensively: if auth-service isn't up yet, or hasn't seeded its own users
 * yet, this just logs a warning and skips rather than crashing startup - it
 * will simply retry (no-op) on every future restart until employees.count()>0.
 */
@Slf4j
@Component
public class DataSeeder implements CommandLineRunner {

    private final EmployeeRepository employeeRepository;
    private final AuthServiceClient authServiceClient;
    private final boolean enabled;

    public DataSeeder(EmployeeRepository employeeRepository, AuthServiceClient authServiceClient,
                       @Value("${eop.seed.enabled}") boolean enabled) {
        this.employeeRepository = employeeRepository;
        this.authServiceClient = authServiceClient;
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled || employeeRepository.count() > 0) {
            return;
        }

        try {
            List<UserRef> newHires = authServiceClient.listByRole("NEW_HIRE");
            List<UserRef> managers = authServiceClient.listByRole("MANAGER");
            if (newHires.isEmpty() || managers.isEmpty()) {
                log.warn("Skipping demo Employee seed: auth-service has no seeded NEW_HIRE/MANAGER users yet (is it up?)");
                return;
            }

            UserRef newHire = newHires.get(0);
            UserRef manager = managers.get(0);

            Employee demoEmployee = new Employee();
            demoEmployee.setUserId(newHire.userId());
            demoEmployee.setFullName("Demo New Hire");
            demoEmployee.setDepartment("Engineering");
            demoEmployee.setManagerUserId(manager.userId());
            demoEmployee.setStatus(EmployeeStatus.NOT_STARTED);
            employeeRepository.save(demoEmployee);

            log.info("Seeded demo Employee row for {} (userId={}), manager {} (userId={})",
                    newHire.email(), newHire.userId(), manager.email(), manager.userId());
        } catch (Exception ex) {
            log.warn("Skipping demo Employee seed: auth-service unreachable or errored ({})", ex.getMessage());
        }
    }

}
