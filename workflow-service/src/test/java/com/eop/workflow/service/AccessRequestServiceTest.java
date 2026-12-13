package com.eop.workflow.service;

import java.util.List;
import java.util.Optional;
import com.eop.workflow.dto.AccessRequestCreateRequest;
import com.eop.workflow.dto.AccessRequestResponse;
import com.eop.workflow.entity.AccessRequest;
import com.eop.workflow.entity.AccessStatus;
import com.eop.workflow.exception.ResourceNotFoundException;
import com.eop.workflow.feign.EmployeeRef;
import com.eop.workflow.feign.EmployeeServiceClient;
import com.eop.workflow.kafka.WorkflowEventProducer;
import com.eop.workflow.repository.AccessRequestRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessRequestServiceTest {

    @Mock
    private AccessRequestRepository accessRequestRepository;
    @Mock
    private EmployeeServiceClient employeeServiceClient;
    @Mock
    private WorkflowEventProducer eventProducer;
    @Mock
    private CompletionPercentageService completionPercentageService;

    @InjectMocks
    private AccessRequestService accessRequestService;

    private static final Long EMPLOYEE_ID = 1L;

    @BeforeEach
    void setUp() {
        lenient().when(employeeServiceClient.getEmployeeById(EMPLOYEE_ID)).thenReturn(sampleEmployeeRef());
        lenient().when(accessRequestRepository.save(any(AccessRequest.class))).thenAnswer(inv -> {
            AccessRequest a = inv.getArgument(0);
            if (a.getAccessId() == null) {
                a.setAccessId(80L);
            }
            return a;
        });
    }

    @Test
    void createAccessRequest_startsAsPending() {
        AccessRequestCreateRequest request = new AccessRequestCreateRequest();
        request.setItemName("Laptop");
        AuthenticatedUser hrActor = new AuthenticatedUser(1L, "admin@eop.local", "HR_ADMIN", null);

        AccessRequestResponse response = accessRequestService.createAccessRequest(EMPLOYEE_ID, request, hrActor);

        assertThat(response.getItemName()).isEqualTo("Laptop");
        assertThat(response.getStatus()).isEqualTo(AccessStatus.PENDING);
    }

    @Test
    void grant_byItUser_setsGrantedByAndTimestamp() {
        AccessRequest accessRequest = pendingAccessRequest();
        when(accessRequestRepository.findById(80L)).thenReturn(Optional.of(accessRequest));

        AuthenticatedUser itActor = new AuthenticatedUser(7L, "it@eop.local", "IT", null);
        AccessRequestResponse response = accessRequestService.grant(80L, itActor);

        assertThat(response.getStatus()).isEqualTo(AccessStatus.GRANTED);
        assertThat(response.getGrantedDate()).isNotNull();
        assertThat(accessRequest.getGrantedByUserId()).isEqualTo(7L);
    }

    @Test
    void grant_accessRequestDoesNotExist_throwsResourceNotFound() {
        when(accessRequestRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accessRequestService.grant(999L, new AuthenticatedUser(7L, "it@eop.local", "IT", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listQueue_withStatusFilter_queriesByThatStatusOnly() {
        when(accessRequestRepository.findByStatus(AccessStatus.PENDING)).thenReturn(List.of(pendingAccessRequest()));

        List<AccessRequestResponse> results = accessRequestService.listQueue(AccessStatus.PENDING);

        assertThat(results).hasSize(1);
        verify(accessRequestRepository).findByStatus(AccessStatus.PENDING);
    }

    @Test
    void listQueue_withNoFilter_returnsEverything() {
        when(accessRequestRepository.findAll()).thenReturn(List.of(pendingAccessRequest()));

        List<AccessRequestResponse> results = accessRequestService.listQueue(null);

        assertThat(results).hasSize(1);
        verify(accessRequestRepository).findAll();
    }

    private AccessRequest pendingAccessRequest() {
        AccessRequest accessRequest = new AccessRequest();
        accessRequest.setAccessId(80L);
        accessRequest.setEmployeeId(EMPLOYEE_ID);
        accessRequest.setItemName("Laptop");
        accessRequest.setStatus(AccessStatus.PENDING);
        return accessRequest;
    }

    private EmployeeRef sampleEmployeeRef() {
        return new EmployeeRef(EMPLOYEE_ID, "Raj Kumar", "raj@eop.local", "Engineering",
                5L, "manager@eop.local", "NOT_STARTED", 0, 100, 100, 100);
    }

}
