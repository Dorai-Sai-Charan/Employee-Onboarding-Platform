package com.eop.workflow.service;

import java.util.Optional;
import com.eop.workflow.dto.ApprovalCreateRequest;
import com.eop.workflow.dto.ApprovalDecisionRequest;
import com.eop.workflow.dto.ApprovalResponse;
import com.eop.workflow.entity.ApprovalItem;
import com.eop.workflow.entity.ApprovalStatus;
import com.eop.workflow.exception.AccessDeniedBusinessException;
import com.eop.workflow.exception.ResourceNotFoundException;
import com.eop.workflow.feign.EmployeeRef;
import com.eop.workflow.feign.EmployeeServiceClient;
import com.eop.workflow.kafka.WorkflowEventProducer;
import com.eop.workflow.repository.ApprovalItemRepository;
import com.eop.workflow.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {

    @Mock
    private ApprovalItemRepository approvalItemRepository;
    @Mock
    private EmployeeServiceClient employeeServiceClient;
    @Mock
    private WorkflowEventProducer eventProducer;
    @Mock
    private CompletionPercentageService completionPercentageService;

    @InjectMocks
    private ApprovalService approvalService;

    private static final Long EMPLOYEE_ID = 1L;
    private static final Long MANAGER_USER_ID = 5L;

    @BeforeEach
    void setUp() {
        lenient().when(employeeServiceClient.getEmployeeById(EMPLOYEE_ID)).thenReturn(sampleEmployeeRef());
        lenient().when(approvalItemRepository.save(any(ApprovalItem.class))).thenAnswer(inv -> {
            ApprovalItem item = inv.getArgument(0);
            if (item.getApprovalId() == null) {
                item.setApprovalId(30L);
            }
            return item;
        });
    }

    @Test
    void listAll_returnsEveryApprovalRegardlessOfStatusOrManager() {
        ApprovalItem pending = pendingApprovalItem();
        ApprovalItem decided = pendingApprovalItem();
        decided.setStatus(ApprovalStatus.APPROVED);
        when(approvalItemRepository.findAll()).thenReturn(java.util.List.of(pending, decided));

        var results = approvalService.listAll();

        assertThat(results).hasSize(2);
    }

    @Test
    void createApproval_assignsTheEmployeesManagerAsDecider() {
        ApprovalCreateRequest request = new ApprovalCreateRequest();
        request.setTitle("Equipment approval");
        AuthenticatedUser hrActor = new AuthenticatedUser(1L, "admin@eop.local", "HR_ADMIN", null);

        ApprovalResponse response = approvalService.createApproval(EMPLOYEE_ID, request, hrActor);

        assertThat(response.getManagerUserId()).isEqualTo(MANAGER_USER_ID);
        assertThat(response.getStatus()).isEqualTo(ApprovalStatus.PENDING);
    }

    @Test
    void decide_byAssignedManager_approves() {
        ApprovalItem item = pendingApprovalItem();
        when(approvalItemRepository.findById(30L)).thenReturn(Optional.of(item));

        ApprovalDecisionRequest request = new ApprovalDecisionRequest();
        request.setStatus(ApprovalStatus.APPROVED);
        request.setComment("Looks good");

        AuthenticatedUser managerActor = new AuthenticatedUser(MANAGER_USER_ID, "manager@eop.local", "MANAGER", null);
        ApprovalResponse response = approvalService.decide(30L, request, managerActor);

        assertThat(response.getStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(response.getDecidedDate()).isNotNull();
    }

    @Test
    void decide_byManagerNotAssignedToThisEmployee_throwsAccessDenied() {
        ApprovalItem item = pendingApprovalItem();
        when(approvalItemRepository.findById(30L)).thenReturn(Optional.of(item));

        ApprovalDecisionRequest request = new ApprovalDecisionRequest();
        request.setStatus(ApprovalStatus.APPROVED);

        AuthenticatedUser wrongManager = new AuthenticatedUser(6L, "other-manager@eop.local", "MANAGER", null);

        assertThatThrownBy(() -> approvalService.decide(30L, request, wrongManager))
                .isInstanceOf(AccessDeniedBusinessException.class);
    }

    @Test
    void decide_withStatusPending_isRejectedAsInvalidInput() {
        ApprovalItem item = pendingApprovalItem();
        when(approvalItemRepository.findById(30L)).thenReturn(Optional.of(item));

        ApprovalDecisionRequest request = new ApprovalDecisionRequest();
        request.setStatus(ApprovalStatus.PENDING);

        AuthenticatedUser managerActor = new AuthenticatedUser(MANAGER_USER_ID, "manager@eop.local", "MANAGER", null);

        assertThatThrownBy(() -> approvalService.decide(30L, request, managerActor))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void decide_approvalItemDoesNotExist_throwsResourceNotFound() {
        when(approvalItemRepository.findById(999L)).thenReturn(Optional.empty());

        ApprovalDecisionRequest request = new ApprovalDecisionRequest();
        request.setStatus(ApprovalStatus.APPROVED);

        assertThatThrownBy(() -> approvalService.decide(999L, request,
                new AuthenticatedUser(MANAGER_USER_ID, "manager@eop.local", "MANAGER", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private ApprovalItem pendingApprovalItem() {
        ApprovalItem item = new ApprovalItem();
        item.setApprovalId(30L);
        item.setEmployeeId(EMPLOYEE_ID);
        item.setManagerUserId(MANAGER_USER_ID);
        item.setTitle("Equipment approval");
        item.setStatus(ApprovalStatus.PENDING);
        return item;
    }

    private EmployeeRef sampleEmployeeRef() {
        return new EmployeeRef(EMPLOYEE_ID, "Raj Kumar", "raj@eop.local", "Engineering",
                MANAGER_USER_ID, "manager@eop.local", "NOT_STARTED", 0, 100, 100, 100);
    }

}
