package com.eop.employee.controller;

import java.util.List;
import com.eop.employee.dto.BulkImportResult;
import com.eop.employee.dto.EmployeeCreateRequest;
import com.eop.employee.dto.EmployeeHierarchyResponse;
import com.eop.employee.dto.EmployeeResponse;
import com.eop.employee.dto.EmployeeStatusUpdateRequest;
import com.eop.employee.dto.ProfileUpdateRequest;
import com.eop.employee.entity.Employee;
import com.eop.employee.exception.AccessDeniedBusinessException;
import com.eop.employee.security.AuthenticatedUser;
import com.eop.employee.service.EmployeeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @PostMapping
    @PreAuthorize("hasRole('HR_ADMIN')")
    public ResponseEntity<EmployeeResponse> create(@Valid @RequestBody EmployeeCreateRequest request,
                                                     @AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(employeeService.createEmployee(request, actor));
    }

    /**
     * CRITICAL: must stay a bare array unconditionally (CONTRACTS.md §6/§7 -
     * confirmed against client/src/pages/EmployeesPage.jsx, which maps over
     * `.data` directly). page/size are optional and, when present, just slice
     * this same array server-side - never introduce a {content:[...]} envelope.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'IT')")
    public List<EmployeeResponse> listAll(@RequestParam(value = "page", required = false) Integer page,
                                           @RequestParam(value = "size", required = false) Integer size) {
        List<EmployeeResponse> all = employeeService.listAll();
        if (page == null || size == null) {
            return all;
        }
        int from = Math.min(Math.max(page, 0) * size, all.size());
        int to = Math.min(from + size, all.size());
        return all.subList(from, to);
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'IT')")
    public List<EmployeeResponse> search(@RequestParam("q") String q) {
        return employeeService.search(q);
    }

    @PostMapping(value = "/bulk-import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('HR_ADMIN')")
    public BulkImportResult bulkImport(@RequestParam("file") MultipartFile file,
                                        @AuthenticationPrincipal AuthenticatedUser actor) {
        return employeeService.bulkImport(file, actor);
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('NEW_HIRE')")
    public EmployeeResponse getOwn(@AuthenticationPrincipal AuthenticatedUser actor) {
        return employeeService.getByUserId(actor.userId());
    }

    @GetMapping("/managed")
    @PreAuthorize("hasRole('MANAGER')")
    public List<EmployeeResponse> listManaged(@AuthenticationPrincipal AuthenticatedUser actor) {
        return employeeService.listByManager(actor.userId());
    }

    @GetMapping("/{id}")
    public EmployeeResponse getById(@PathVariable("id") Long id, @AuthenticationPrincipal AuthenticatedUser actor) {
        assertCanView(id, actor);
        return employeeService.getById(id);
    }

    @GetMapping("/{id}/hierarchy")
    public EmployeeHierarchyResponse hierarchy(@PathVariable("id") Long id, @AuthenticationPrincipal AuthenticatedUser actor) {
        assertCanView(id, actor);
        return employeeService.getHierarchy(id);
    }

    @PutMapping("/{id}/profile")
    @PreAuthorize("hasRole('NEW_HIRE')")
    public EmployeeResponse updateProfile(@PathVariable("id") Long id, @RequestBody ProfileUpdateRequest request,
                                           @AuthenticationPrincipal AuthenticatedUser actor) {
        if (!id.equals(actor.employeeId())) {
            throw new AccessDeniedBusinessException("You can only edit your own profile");
        }
        return employeeService.updateProfile(id, request, actor);
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('HR_ADMIN')")
    public EmployeeResponse updateStatus(@PathVariable("id") Long id, @RequestBody EmployeeStatusUpdateRequest request) {
        return employeeService.updateStatusDirect(id, request.getStatus());
    }

    private void assertCanView(Long employeeId, AuthenticatedUser actor) {
        switch (actor.role()) {
            case "HR_ADMIN", "IT" -> { /* full visibility */ }
            case "NEW_HIRE" -> {
                if (!employeeId.equals(actor.employeeId())) {
                    throw new AccessDeniedBusinessException("You can only view your own record");
                }
            }
            case "MANAGER" -> {
                Employee employee = employeeService.getEmployeeOrThrow(employeeId);
                if (!employee.getManagerUserId().equals(actor.userId())) {
                    throw new AccessDeniedBusinessException("You can only view your own direct reports");
                }
            }
            default -> throw new AccessDeniedBusinessException("Unknown role");
        }
    }

}
