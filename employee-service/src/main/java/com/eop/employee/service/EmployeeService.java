package com.eop.employee.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import com.eop.employee.dto.BulkImportResult;
import com.eop.employee.dto.EmployeeCreateRequest;
import com.eop.employee.dto.EmployeeHierarchyResponse;
import com.eop.employee.dto.EmployeeHierarchyResponse.HierarchyEntry;
import com.eop.employee.dto.EmployeeResponse;
import com.eop.employee.dto.ProfileUpdateRequest;
import com.eop.employee.entity.Employee;
import com.eop.employee.entity.EmployeeStatus;
import com.eop.employee.exception.ResourceNotFoundException;
import com.eop.employee.feign.AuthServiceClient;
import com.eop.employee.feign.NewHireResult;
import com.eop.employee.feign.UserRef;
import com.eop.employee.kafka.EmployeeEventProducer;
import com.eop.employee.repository.EmployeeRepository;
import com.eop.employee.security.AuthenticatedUser;
import feign.FeignException;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final AuthServiceClient authServiceClient;
    private final EmployeeEventProducer employeeEventProducer;

    public EmployeeService(EmployeeRepository employeeRepository, AuthServiceClient authServiceClient,
                            EmployeeEventProducer employeeEventProducer) {
        this.employeeRepository = employeeRepository;
        this.authServiceClient = authServiceClient;
        this.employeeEventProducer = employeeEventProducer;
    }

    @Transactional
    public EmployeeResponse createEmployee(EmployeeCreateRequest request, AuthenticatedUser actor) {
        UserRef manager = authServiceClient.getUserById(request.getManagerUserId());
        if (manager == null || !"MANAGER".equals(manager.role())) {
            throw new IllegalArgumentException("Selected manager must have role MANAGER");
        }

        NewHireResult newHire;
        try {
            newHire = authServiceClient.createNewHire(Map.of("email", request.getEmail()));
        } catch (FeignException.Conflict ex) {
            throw new IllegalArgumentException("A user with this email already exists");
        }

        Employee employee = new Employee();
        employee.setUserId(newHire.userId());
        employee.setFullName(request.getFullName());
        employee.setDepartment(request.getDepartment());
        employee.setManagerUserId(request.getManagerUserId());
        employee.setStatus(EmployeeStatus.NOT_STARTED);
        employee.setProfileCompletionPct(computeProfileCompletion(employee));
        employee = employeeRepository.save(employee);

        employeeEventProducer.recordAuditLog(actor.userId(), actor.role(), "EMPLOYEE_CREATED",
                employee.getEmployeeId(), Map.of("fullName", employee.getFullName(), "department", employee.getDepartment()));
        employeeEventProducer.sendCredentialEmail(request.getEmail(), employee.getFullName(),
                employee.getEmployeeId(), newHire.tempPassword());

        return toResponse(employee);
    }

    @Bulkhead(name = "api-calls")
    public List<EmployeeResponse> listAll() {
        return toResponseList(employeeRepository.findAll());
    }

    @Bulkhead(name = "api-calls")
    public List<EmployeeResponse> listByManager(Long managerUserId) {
        return toResponseList(employeeRepository.findByManagerUserId(managerUserId));
    }

    @Bulkhead(name = "api-calls")
    public List<EmployeeResponse> search(String q) {
        String needle = q == null ? "" : q.toLowerCase();
        return toResponseList(employeeRepository.findAll()).stream()
                .filter(r -> containsIgnoreCase(r.getFullName(), needle)
                        || containsIgnoreCase(r.getEmail(), needle)
                        || containsIgnoreCase(r.getDepartment(), needle))
                .toList();
    }

    private boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase().contains(needle);
    }

    public EmployeeResponse getById(Long employeeId) {
        return toResponse(getEmployeeOrThrow(employeeId));
    }

    public EmployeeResponse getByUserId(Long userId) {
        Employee employee = employeeRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("No employee record for this account"));
        return toResponse(employee);
    }

    public Employee getEmployeeOrThrow(Long employeeId) {
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + employeeId));
    }

    @Transactional
    public EmployeeResponse updateProfile(Long employeeId, ProfileUpdateRequest request, AuthenticatedUser actor) {
        Employee employee = getEmployeeOrThrow(employeeId);
        employee.setPhone(request.getPhone());
        employee.setAddress(request.getAddress());
        employee.setEmergencyContactName(request.getEmergencyContactName());
        employee.setEmergencyContactPhone(request.getEmergencyContactPhone());
        employee.setProfileCompletionPct(computeProfileCompletion(employee));
        recomputeStatus(employee);
        employee = employeeRepository.save(employee);

        employeeEventProducer.recordAuditLog(actor.userId(), actor.role(), "PROFILE_UPDATED",
                employee.getEmployeeId(), Map.of("profileCompletionPct", employee.getProfileCompletionPct()));

        return toResponse(employee);
    }

    /** HR_ADMIN direct status override - separate from the automatic recompute below. */
    @Transactional
    public EmployeeResponse updateStatusDirect(Long employeeId, EmployeeStatus status) {
        Employee employee = getEmployeeOrThrow(employeeId);
        employee.setStatus(status);
        employeeRepository.save(employee);
        return toResponse(employee);
    }

    /**
     * Not annotated @Transactional deliberately: bulkImport calls
     * createEmployee(...) via plain self-invocation (bypasses the Spring AOP
     * proxy, so createEmployee's own @Transactional has no effect here
     * anyway), and each JpaRepository.save() call gets its own independent
     * transaction courtesy of SimpleJpaRepository. That means one bad CSV
     * row's exception, caught below, never rolls back rows already
     * committed earlier in the same file - exactly the "don't fail the
     * whole batch on one bad row" behavior this endpoint needs.
     */
    @Bulkhead(name = "batch-operations")
    public BulkImportResult bulkImport(MultipartFile file, AuthenticatedUser actor) {
        int imported = 0;
        List<String> errors = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            int rowNum = 0;
            while ((line = reader.readLine()) != null) {
                rowNum++;
                if (line.isBlank()) {
                    continue;
                }
                if (rowNum == 1 && looksLikeHeader(line)) {
                    continue;
                }
                try {
                    processBulkRow(line, actor);
                    imported++;
                } catch (Exception ex) {
                    errors.add("Row " + rowNum + ": " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            errors.add("Failed to read file: " + ex.getMessage());
        }

        return BulkImportResult.builder().imported(imported).failed(errors.size()).errors(errors).build();
    }

    private boolean looksLikeHeader(String line) {
        String lower = line.toLowerCase();
        return lower.contains("email") && lower.contains("fullname");
    }

    private void processBulkRow(String line, AuthenticatedUser actor) {
        String[] cols = line.split(",", -1);
        if (cols.length < 4) {
            throw new IllegalArgumentException("expected 4 columns: fullName,email,department,managerUserId");
        }
        EmployeeCreateRequest request = new EmployeeCreateRequest();
        request.setFullName(cols[0].trim());
        request.setEmail(cols[1].trim());
        request.setDepartment(cols[2].trim());
        try {
            request.setManagerUserId(Long.valueOf(cols[3].trim()));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("managerUserId must be numeric: " + cols[3]);
        }
        createEmployee(request, actor);
    }

    @Bulkhead(name = "api-calls")
    public EmployeeHierarchyResponse getHierarchy(Long employeeId) {
        List<HierarchyEntry> chain = new ArrayList<>();
        Employee current = getEmployeeOrThrow(employeeId);
        UserRef self = authServiceClient.getUserById(current.getUserId());
        chain.add(new HierarchyEntry(0, current.getFullName(), self != null ? self.email() : null,
                self != null ? self.role() : null));

        Long managerUserId = current.getManagerUserId();
        Set<Long> seen = new HashSet<>();
        int level = 1;
        while (managerUserId != null && seen.add(managerUserId) && level <= 10) {
            UserRef manager = authServiceClient.getUserById(managerUserId);
            chain.add(new HierarchyEntry(level, null, manager != null ? manager.email() : null,
                    manager != null ? manager.role() : null));

            Optional<Employee> managerAsEmployee = employeeRepository.findByUserId(managerUserId);
            if (managerAsEmployee.isEmpty()) {
                break;
            }
            managerUserId = managerAsEmployee.get().getManagerUserId();
            level++;
        }

        return new EmployeeHierarchyResponse(chain);
    }

    /**
     * Rewritten to read the 4 cached percentage fields already on the
     * Employee entity instead of live-querying task/approval/access
     * repositories, which no longer exist in this service - workflow-service
     * now owns that data and keeps taskCompletionPct/approvalCompletionPct/
     * accessCompletionPct in sync via the employee-completion-events topic.
     * Same exact status-decision formula as today's monolith.
     */
    public void recomputeStatus(Employee employee) {
        int profilePct = employee.getProfileCompletionPct();
        int taskPct = employee.getTaskCompletionPct();
        int approvalPct = employee.getApprovalCompletionPct();
        int accessPct = employee.getAccessCompletionPct();

        if (profilePct == 100 && taskPct == 100 && approvalPct == 100 && accessPct == 100) {
            employee.setStatus(EmployeeStatus.COMPLETED);
        } else if (hasAnyRealProgress(profilePct, taskPct, approvalPct, accessPct)) {
            employee.setStatus(EmployeeStatus.IN_PROGRESS);
        } else {
            employee.setStatus(EmployeeStatus.NOT_STARTED);
        }
    }

    /**
     * Matches the spirit of today's monolith hasAnyRealProgress: an empty
     * category there counted as "no progress" (live query returned no rows).
     * Here there's no live query - the cached pct is still at its vacuous
     * 100% default until workflow-service publishes a real update, so "any
     * of the 3 cached pcts < 100" is the equivalent "not still vacuous" signal.
     */
    private boolean hasAnyRealProgress(int profilePct, int taskPct, int approvalPct, int accessPct) {
        return profilePct > 0 || taskPct < 100 || approvalPct < 100 || accessPct < 100;
    }

    private int computeProfileCompletion(Employee employee) {
        String[] fields = {
                employee.getFullName(), employee.getDepartment(), employee.getPhone(),
                employee.getAddress(), employee.getEmergencyContactName(), employee.getEmergencyContactPhone()
        };
        long filled = 0;
        for (String field : fields) {
            if (field != null && !field.isBlank()) {
                filled++;
            }
        }
        return (int) Math.round((filled * 100.0) / fields.length);
    }

    public EmployeeResponse toResponse(Employee employee) {
        UserRef user = authServiceClient.getUserById(employee.getUserId());
        UserRef manager = authServiceClient.getUserById(employee.getManagerUserId());
        return buildResponse(employee, user, manager);
    }

    private List<EmployeeResponse> toResponseList(List<Employee> employees) {
        Map<Long, UserRef> cache = new HashMap<>();
        return employees.stream()
                .map(e -> buildResponse(e,
                        cache.computeIfAbsent(e.getUserId(), authServiceClient::getUserById),
                        cache.computeIfAbsent(e.getManagerUserId(), authServiceClient::getUserById)))
                .toList();
    }

    private EmployeeResponse buildResponse(Employee employee, UserRef user, UserRef manager) {
        return EmployeeResponse.builder()
                .employeeId(employee.getEmployeeId())
                .fullName(employee.getFullName())
                .email(user != null ? user.email() : null)
                .department(employee.getDepartment())
                .managerUserId(employee.getManagerUserId())
                .managerName(manager != null ? manager.email() : null)
                .status(employee.getStatus())
                .profileCompletionPct(employee.getProfileCompletionPct())
                .taskCompletionPct(employee.getTaskCompletionPct())
                .approvalCompletionPct(employee.getApprovalCompletionPct())
                .accessCompletionPct(employee.getAccessCompletionPct())
                .build();
    }

}
