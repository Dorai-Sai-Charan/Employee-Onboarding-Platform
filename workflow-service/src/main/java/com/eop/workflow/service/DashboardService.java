package com.eop.workflow.service;

import java.util.List;
import com.eop.workflow.dto.DashboardSummaryResponse;
import com.eop.workflow.dto.EmployeeResponse;
import com.eop.workflow.entity.AccessStatus;
import com.eop.workflow.entity.ApprovalStatus;
import com.eop.workflow.exception.ResourceNotFoundException;
import com.eop.workflow.feign.EmployeeDirectoryClient;
import com.eop.workflow.repository.AccessRequestRepository;
import com.eop.workflow.repository.ApprovalItemRepository;
import com.eop.workflow.security.AuthenticatedUser;
import feign.FeignException;
import org.springframework.stereotype.Service;

/**
 * Identical 4-role-branch behavior to the monolith's DashboardService. The
 * "list all employees" (HR/IT) and "list my direct reports" (Manager) lookups
 * that used to be in-process EmployeeService calls are now Feign calls to
 * employee-service's own public endpoints via EmployeeDirectoryClient - see
 * ForwardedHeadersFeignConfig for why that's a separate client from the pinned
 * /internal/employees contract.
 */
@Service
public class DashboardService {

    private final EmployeeDirectoryClient employeeDirectoryClient;
    private final ApprovalItemRepository approvalItemRepository;
    private final AccessRequestRepository accessRequestRepository;

    public DashboardService(EmployeeDirectoryClient employeeDirectoryClient,
                             ApprovalItemRepository approvalItemRepository, AccessRequestRepository accessRequestRepository) {
        this.employeeDirectoryClient = employeeDirectoryClient;
        this.approvalItemRepository = approvalItemRepository;
        this.accessRequestRepository = accessRequestRepository;
    }

    public DashboardSummaryResponse summaryFor(AuthenticatedUser actor) {
        return switch (actor.role()) {
            case "HR_ADMIN" -> hrSummary();
            case "MANAGER" -> managerSummary(actor);
            case "IT" -> itSummary();
            case "NEW_HIRE" -> newHireSummary(actor);
            default -> throw new IllegalStateException("Unknown role: " + actor.role());
        };
    }

    private DashboardSummaryResponse hrSummary() {
        List<EmployeeResponse> employees = employeeDirectoryClient.listAll();
        int pendingApprovals = (int) approvalItemRepository.findAll().stream()
                .filter(a -> a.getStatus() == ApprovalStatus.PENDING).count();
        int pendingAccess = accessRequestRepository.findByStatus(AccessStatus.PENDING).size();
        return new DashboardSummaryResponse("HR_ADMIN", employees, pendingAccess, pendingApprovals);
    }

    private DashboardSummaryResponse managerSummary(AuthenticatedUser actor) {
        List<EmployeeResponse> employees = employeeDirectoryClient.listManaged();
        int pendingApprovals = approvalItemRepository.findByManagerUserIdAndStatus(actor.userId(), ApprovalStatus.PENDING).size();
        return new DashboardSummaryResponse("MANAGER", employees, 0, pendingApprovals);
    }

    private DashboardSummaryResponse itSummary() {
        List<EmployeeResponse> employees = employeeDirectoryClient.listAll();
        int pendingAccess = accessRequestRepository.findByStatus(AccessStatus.PENDING).size();
        return new DashboardSummaryResponse("IT", employees, pendingAccess, 0);
    }

    // Deliberately NOT using actor.hasEmployeeId()/actor.employeeId() here -
    // found via end-to-end testing that this is always false/null post-split
    // (auth-service can no longer resolve a user's linked employee into the
    // JWT). employeeDirectoryClient.getOwn() resolves "my employee record"
    // purely from the caller's forwarded identity, same as
    // EmployeeController.getOwn() does on the employee-service side.
    private DashboardSummaryResponse newHireSummary(AuthenticatedUser actor) {
        try {
            EmployeeResponse own = employeeDirectoryClient.getOwn();
            return new DashboardSummaryResponse("NEW_HIRE", List.of(own), 0, 0);
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("No employee record linked to this account");
        }
    }

}
