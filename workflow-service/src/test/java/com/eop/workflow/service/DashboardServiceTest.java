package com.eop.workflow.service;

import java.util.List;
import com.eop.workflow.dto.EmployeeResponse;
import com.eop.workflow.entity.AccessStatus;
import com.eop.workflow.entity.ApprovalItem;
import com.eop.workflow.entity.ApprovalStatus;
import com.eop.workflow.exception.ResourceNotFoundException;
import com.eop.workflow.feign.EmployeeDirectoryClient;
import com.eop.workflow.feign.EmployeeRef;
import com.eop.workflow.feign.EmployeeServiceClient;
import com.eop.workflow.repository.AccessRequestRepository;
import com.eop.workflow.repository.ApprovalItemRepository;
import com.eop.workflow.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private EmployeeDirectoryClient employeeDirectoryClient;
    @Mock
    private EmployeeServiceClient employeeServiceClient;
    @Mock
    private ApprovalItemRepository approvalItemRepository;
    @Mock
    private AccessRequestRepository accessRequestRepository;

    @InjectMocks
    private DashboardService dashboardService;

    @Test
    void summaryFor_hrAdmin_seesAllEmployeesAndOrgWideCounts() {
        when(employeeDirectoryClient.listAll()).thenReturn(List.of(
                EmployeeResponse.builder().employeeId(1L).build(), EmployeeResponse.builder().employeeId(2L).build()));
        when(approvalItemRepository.findAll()).thenReturn(List.of(pendingApproval(), decidedApproval()));
        when(accessRequestRepository.findByStatus(AccessStatus.PENDING)).thenReturn(List.of(new com.eop.workflow.entity.AccessRequest()));

        var summary = dashboardService.summaryFor(new AuthenticatedUser(1L, "admin@eop.local", "HR_ADMIN", null));

        assertThat(summary.getEmployees()).hasSize(2);
        assertThat(summary.getPendingApprovalCount()).isEqualTo(1);
        assertThat(summary.getPendingAccessCount()).isEqualTo(1);
    }

    @Test
    void summaryFor_manager_seesOnlyOwnDirectReports() {
        when(employeeDirectoryClient.listManaged()).thenReturn(List.of(EmployeeResponse.builder().employeeId(3L).build()));
        when(approvalItemRepository.findByManagerUserIdAndStatus(5L, ApprovalStatus.PENDING)).thenReturn(List.of(pendingApproval()));

        var summary = dashboardService.summaryFor(new AuthenticatedUser(5L, "manager@eop.local", "MANAGER", null));

        assertThat(summary.getEmployees()).hasSize(1);
        assertThat(summary.getPendingApprovalCount()).isEqualTo(1);
        assertThat(summary.getPendingAccessCount()).isEqualTo(0);
    }

    @Test
    void summaryFor_it_seesAllEmployeesAndAccessCountOnly() {
        when(employeeDirectoryClient.listAll()).thenReturn(List.of(EmployeeResponse.builder().employeeId(1L).build()));
        when(accessRequestRepository.findByStatus(AccessStatus.PENDING)).thenReturn(
                List.of(new com.eop.workflow.entity.AccessRequest(), new com.eop.workflow.entity.AccessRequest()));

        var summary = dashboardService.summaryFor(new AuthenticatedUser(7L, "it@eop.local", "IT", null));

        assertThat(summary.getPendingAccessCount()).isEqualTo(2);
        assertThat(summary.getPendingApprovalCount()).isEqualTo(0);
    }

    @Test
    void summaryFor_newHire_seesOnlyOwnRecord() {
        when(employeeDirectoryClient.getOwn()).thenReturn(
                EmployeeResponse.builder().employeeId(3L).fullName("Raj Kumar").email("raj@eop.local").build());

        var summary = dashboardService.summaryFor(new AuthenticatedUser(10L, "raj@eop.local", "NEW_HIRE", 3L));

        assertThat(summary.getEmployees()).extracting(EmployeeResponse::getEmployeeId).containsExactly(3L);
    }

    @Test
    void summaryFor_newHireWithNoLinkedEmployee_throwsResourceNotFound() {
        when(employeeDirectoryClient.getOwn()).thenThrow(feign.FeignException.NotFound.class);

        assertThatThrownBy(() -> dashboardService.summaryFor(new AuthenticatedUser(10L, "raj@eop.local", "NEW_HIRE", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private ApprovalItem pendingApproval() {
        ApprovalItem item = new ApprovalItem();
        item.setStatus(ApprovalStatus.PENDING);
        return item;
    }

    private ApprovalItem decidedApproval() {
        ApprovalItem item = new ApprovalItem();
        item.setStatus(ApprovalStatus.APPROVED);
        return item;
    }

}
