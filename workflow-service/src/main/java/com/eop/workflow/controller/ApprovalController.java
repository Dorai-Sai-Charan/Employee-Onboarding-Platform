package com.eop.workflow.controller;

import java.util.List;
import com.eop.workflow.dto.ApprovalCreateRequest;
import com.eop.workflow.dto.ApprovalDecisionRequest;
import com.eop.workflow.dto.ApprovalResponse;
import com.eop.workflow.security.AuthenticatedUser;
import com.eop.workflow.service.ApprovalService;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApprovalController {

    private final ApprovalService approvalService;

    public ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @PostMapping("/api/employees/{employeeId}/approvals")
    @PreAuthorize("hasRole('HR_ADMIN')")
    public ResponseEntity<ApprovalResponse> create(@PathVariable("employeeId") Long employeeId, @Valid @RequestBody ApprovalCreateRequest request,
                                                    @AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(approvalService.createApproval(employeeId, request, actor));
    }

    @GetMapping("/api/employees/{employeeId}/approvals")
    public List<ApprovalResponse> listByEmployee(@PathVariable("employeeId") Long employeeId) {
        return approvalService.listByEmployee(employeeId);
    }

    @GetMapping("/api/approvals/pending")
    @PreAuthorize("hasRole('MANAGER')")
    public List<ApprovalResponse> listPendingForManager(@AuthenticationPrincipal AuthenticatedUser actor) {
        return approvalService.listForManager(actor.userId());
    }

    @GetMapping("/api/approvals")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
    public List<ApprovalResponse> listAll() {
        return approvalService.listAll();
    }

    @PatchMapping("/api/approvals/{approvalId}/decision")
    @PreAuthorize("hasRole('MANAGER')")
    public ApprovalResponse decide(@PathVariable("approvalId") Long approvalId, @Valid @RequestBody ApprovalDecisionRequest request,
                                    @AuthenticationPrincipal AuthenticatedUser actor) {
        return approvalService.decide(approvalId, request, actor);
    }

}
