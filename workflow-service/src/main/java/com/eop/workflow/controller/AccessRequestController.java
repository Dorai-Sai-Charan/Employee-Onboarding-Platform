package com.eop.workflow.controller;

import java.util.List;
import com.eop.workflow.dto.AccessRequestCreateRequest;
import com.eop.workflow.dto.AccessRequestResponse;
import com.eop.workflow.entity.AccessStatus;
import com.eop.workflow.security.AuthenticatedUser;
import com.eop.workflow.service.AccessRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccessRequestController {

    private final AccessRequestService accessRequestService;

    public AccessRequestController(AccessRequestService accessRequestService) {
        this.accessRequestService = accessRequestService;
    }

    @PostMapping("/api/employees/{employeeId}/access-requests")
    @PreAuthorize("hasRole('HR_ADMIN')")
    public ResponseEntity<AccessRequestResponse> create(@PathVariable("employeeId") Long employeeId,
                                                          @Valid @RequestBody AccessRequestCreateRequest request,
                                                          @AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accessRequestService.createAccessRequest(employeeId, request, actor));
    }

    @GetMapping("/api/employees/{employeeId}/access-requests")
    public List<AccessRequestResponse> listByEmployee(@PathVariable("employeeId") Long employeeId) {
        return accessRequestService.listByEmployee(employeeId);
    }

    @GetMapping("/api/access-requests")
    @PreAuthorize("hasAnyRole('IT', 'HR_ADMIN')")
    public List<AccessRequestResponse> listQueue(@RequestParam(value = "status", required = false) AccessStatus status) {
        return accessRequestService.listQueue(status);
    }

    @PatchMapping("/api/access-requests/{accessId}/grant")
    @PreAuthorize("hasRole('IT')")
    public AccessRequestResponse grant(@PathVariable("accessId") Long accessId, @AuthenticationPrincipal AuthenticatedUser actor) {
        return accessRequestService.grant(accessId, actor);
    }

}
