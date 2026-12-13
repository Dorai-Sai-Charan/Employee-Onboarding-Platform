package com.eop.workflow.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.eop.workflow.dto.AccessRequestCreateRequest;
import com.eop.workflow.dto.AccessRequestResponse;
import com.eop.workflow.entity.AccessRequest;
import com.eop.workflow.entity.AccessStatus;
import com.eop.workflow.entity.Role;
import com.eop.workflow.exception.ResourceNotFoundException;
import com.eop.workflow.feign.EmployeeRef;
import com.eop.workflow.feign.EmployeeServiceClient;
import com.eop.workflow.kafka.WorkflowEventProducer;
import com.eop.workflow.repository.AccessRequestRepository;
import com.eop.workflow.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccessRequestService {

    private final AccessRequestRepository accessRequestRepository;
    private final EmployeeServiceClient employeeServiceClient;
    private final WorkflowEventProducer eventProducer;
    private final CompletionPercentageService completionPercentageService;

    public AccessRequestService(AccessRequestRepository accessRequestRepository, EmployeeServiceClient employeeServiceClient,
                                 WorkflowEventProducer eventProducer, CompletionPercentageService completionPercentageService) {
        this.accessRequestRepository = accessRequestRepository;
        this.employeeServiceClient = employeeServiceClient;
        this.eventProducer = eventProducer;
        this.completionPercentageService = completionPercentageService;
    }

    @Transactional
    public AccessRequestResponse createAccessRequest(Long employeeId, AccessRequestCreateRequest request, AuthenticatedUser actor) {
        EmployeeRef employee = employeeServiceClient.getEmployeeById(employeeId);

        AccessRequest accessRequest = new AccessRequest();
        accessRequest.setEmployeeId(employeeId);
        accessRequest.setItemName(request.getItemName());
        accessRequest.setStatus(AccessStatus.PENDING);
        accessRequest = accessRequestRepository.save(accessRequest);

        eventProducer.recordAuditLog(actor.userId(), Role.valueOf(actor.role()), "ACCESS_REQUEST_CREATED",
                employeeId, Map.of("itemName", accessRequest.getItemName()));

        return toResponse(accessRequest, new HashMap<>(Map.of(employeeId, employee)));
    }

    public List<AccessRequestResponse> listByEmployee(Long employeeId) {
        Map<Long, EmployeeRef> employeeCache = new HashMap<>();
        return accessRequestRepository.findByEmployeeId(employeeId).stream()
                .map(item -> toResponse(item, employeeCache)).toList();
    }

    public List<AccessRequestResponse> listQueue(AccessStatus status) {
        List<AccessRequest> items = status == null ? accessRequestRepository.findAll() : accessRequestRepository.findByStatus(status);
        Map<Long, EmployeeRef> employeeCache = new HashMap<>();
        return items.stream().map(item -> toResponse(item, employeeCache)).toList();
    }

    @Transactional
    public AccessRequestResponse grant(Long accessId, AuthenticatedUser actor) {
        AccessRequest accessRequest = accessRequestRepository.findById(accessId)
                .orElseThrow(() -> new ResourceNotFoundException("Access request not found: " + accessId));

        // No lookup needed - the actor's own id from the gateway-derived
        // AuthenticatedUser is stored directly (no local `users` table anymore).
        accessRequest.setStatus(AccessStatus.GRANTED);
        accessRequest.setGrantedByUserId(actor.userId());
        accessRequest.setGrantedDate(LocalDateTime.now());
        accessRequest = accessRequestRepository.save(accessRequest);

        completionPercentageService.recomputeAndPublish(accessRequest.getEmployeeId());

        eventProducer.recordAuditLog(actor.userId(), Role.IT, "ACCESS_GRANTED",
                accessRequest.getEmployeeId(), Map.of("itemName", accessRequest.getItemName()));

        return toResponse(accessRequest, new HashMap<>());
    }

    private AccessRequestResponse toResponse(AccessRequest accessRequest, Map<Long, EmployeeRef> employeeCache) {
        EmployeeRef employee = employeeCache.computeIfAbsent(accessRequest.getEmployeeId(), employeeServiceClient::getEmployeeById);
        return AccessRequestResponse.builder()
                .accessId(accessRequest.getAccessId())
                .employeeId(accessRequest.getEmployeeId())
                .employeeName(employee.fullName())
                .itemName(accessRequest.getItemName())
                .status(accessRequest.getStatus())
                .grantedDate(accessRequest.getGrantedDate())
                .build();
    }

}
