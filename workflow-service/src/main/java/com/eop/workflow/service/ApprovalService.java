package com.eop.workflow.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.eop.workflow.dto.ApprovalCreateRequest;
import com.eop.workflow.dto.ApprovalDecisionRequest;
import com.eop.workflow.dto.ApprovalResponse;
import com.eop.workflow.entity.ApprovalItem;
import com.eop.workflow.entity.ApprovalStatus;
import com.eop.workflow.entity.Role;
import com.eop.workflow.exception.AccessDeniedBusinessException;
import com.eop.workflow.exception.ResourceNotFoundException;
import com.eop.workflow.feign.EmployeeRef;
import com.eop.workflow.feign.EmployeeServiceClient;
import com.eop.workflow.kafka.WorkflowEventProducer;
import com.eop.workflow.repository.ApprovalItemRepository;
import com.eop.workflow.security.AuthenticatedUser;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApprovalService {

    private final ApprovalItemRepository approvalItemRepository;
    private final EmployeeServiceClient employeeServiceClient;
    private final WorkflowEventProducer eventProducer;
    private final CompletionPercentageService completionPercentageService;

    public ApprovalService(ApprovalItemRepository approvalItemRepository, EmployeeServiceClient employeeServiceClient,
                            WorkflowEventProducer eventProducer, CompletionPercentageService completionPercentageService) {
        this.approvalItemRepository = approvalItemRepository;
        this.employeeServiceClient = employeeServiceClient;
        this.eventProducer = eventProducer;
        this.completionPercentageService = completionPercentageService;
    }

    @Bulkhead(name = "approval-operations")
    @Transactional
    public ApprovalResponse createApproval(Long employeeId, ApprovalCreateRequest request, AuthenticatedUser actor) {
        EmployeeRef employee = employeeServiceClient.getEmployeeById(employeeId);

        ApprovalItem item = new ApprovalItem();
        item.setEmployeeId(employeeId);
        item.setManagerUserId(employee.managerUserId());
        item.setTitle(request.getTitle());
        item.setStatus(ApprovalStatus.PENDING);
        item = approvalItemRepository.save(item);

        eventProducer.recordAuditLog(actor.userId(), Role.valueOf(actor.role()), "APPROVAL_CREATED",
                employeeId, Map.of("title", item.getTitle()));

        return toResponse(item, new HashMap<>(Map.of(employeeId, employee)));
    }

    public List<ApprovalResponse> listByEmployee(Long employeeId) {
        Map<Long, EmployeeRef> employeeCache = new HashMap<>();
        return approvalItemRepository.findByEmployeeId(employeeId).stream()
                .map(item -> toResponse(item, employeeCache)).toList();
    }

    public List<ApprovalResponse> listForManager(Long managerUserId) {
        Map<Long, EmployeeRef> employeeCache = new HashMap<>();
        return approvalItemRepository.findByManagerUserId(managerUserId).stream()
                .map(item -> toResponse(item, employeeCache)).toList();
    }

    public List<ApprovalResponse> listAll() {
        Map<Long, EmployeeRef> employeeCache = new HashMap<>();
        return approvalItemRepository.findAll().stream()
                .map(item -> toResponse(item, employeeCache)).toList();
    }

    @Bulkhead(name = "approval-operations")
    @Transactional
    public ApprovalResponse decide(Long approvalId, ApprovalDecisionRequest request, AuthenticatedUser actor) {
        ApprovalItem item = approvalItemRepository.findById(approvalId)
                .orElseThrow(() -> new ResourceNotFoundException("Approval item not found: " + approvalId));

        if (!item.getManagerUserId().equals(actor.userId())) {
            throw new AccessDeniedBusinessException("Only the assigned manager can decide this approval");
        }
        if (request.getStatus() == ApprovalStatus.PENDING) {
            throw new IllegalArgumentException("Decision must be APPROVED or REJECTED");
        }

        item.setStatus(request.getStatus());
        item.setComment(request.getComment());
        item.setDecidedDate(LocalDateTime.now());
        item = approvalItemRepository.save(item);

        completionPercentageService.recomputeAndPublish(item.getEmployeeId());

        eventProducer.recordAuditLog(actor.userId(), Role.MANAGER, "APPROVAL_DECIDED",
                item.getEmployeeId(), Map.of("title", item.getTitle(), "decision", item.getStatus().name()));

        return toResponse(item, new HashMap<>());
    }

    private ApprovalResponse toResponse(ApprovalItem item, Map<Long, EmployeeRef> employeeCache) {
        EmployeeRef employee = employeeCache.computeIfAbsent(item.getEmployeeId(), employeeServiceClient::getEmployeeById);
        return ApprovalResponse.builder()
                .approvalId(item.getApprovalId())
                .employeeId(item.getEmployeeId())
                .employeeName(employee.fullName())
                .managerUserId(item.getManagerUserId())
                .title(item.getTitle())
                .status(item.getStatus())
                .comment(item.getComment())
                .decidedDate(item.getDecidedDate())
                .build();
    }

}
