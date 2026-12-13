package com.eop.workflow.service;

import com.eop.workflow.entity.AccessStatus;
import com.eop.workflow.entity.ApprovalStatus;
import com.eop.workflow.entity.TaskStatus;
import com.eop.workflow.kafka.CompletionEventProducer;
import com.eop.workflow.repository.AccessRequestRepository;
import com.eop.workflow.repository.ApprovalItemRepository;
import com.eop.workflow.repository.OnboardingTaskRepository;
import org.springframework.stereotype.Component;

/**
 * Reproduces the EXACT formulas from the monolith's
 * EmployeeService.compute{Task,Approval,Access}CompletionPct (empty category
 * ⇒ 100%, else round(count-matching-terminal-state * 100 / total)) - this
 * service now owns tasks/approval_items/access_requests, so it computes these
 * locally instead of employee-service doing it in-process.
 *
 * Shared by TaskService.updateStatus, ApprovalService.decide, and
 * AccessRequestService.grant - the same 3 call sites that today call
 * employeeService.recomputeStatus(employee) - to recompute all 3 percentages
 * fresh and publish them together (CONTRACTS.md §3.2), keeping the
 * employee-service consumer's job trivial (always 3 fresh values, no partial
 * payloads to merge).
 */
@Component
public class CompletionPercentageService {

    private final OnboardingTaskRepository taskRepository;
    private final ApprovalItemRepository approvalItemRepository;
    private final AccessRequestRepository accessRequestRepository;
    private final CompletionEventProducer completionEventProducer;

    public CompletionPercentageService(OnboardingTaskRepository taskRepository,
                                        ApprovalItemRepository approvalItemRepository,
                                        AccessRequestRepository accessRequestRepository,
                                        CompletionEventProducer completionEventProducer) {
        this.taskRepository = taskRepository;
        this.approvalItemRepository = approvalItemRepository;
        this.accessRequestRepository = accessRequestRepository;
        this.completionEventProducer = completionEventProducer;
    }

    public int computeTaskCompletionPct(Long employeeId) {
        var tasks = taskRepository.findByEmployeeId(employeeId);
        if (tasks.isEmpty()) {
            return 100;
        }
        long completed = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        return (int) Math.round((completed * 100.0) / tasks.size());
    }

    public int computeApprovalCompletionPct(Long employeeId) {
        var approvals = approvalItemRepository.findByEmployeeId(employeeId);
        if (approvals.isEmpty()) {
            return 100;
        }
        long decided = approvals.stream().filter(a -> a.getStatus() != ApprovalStatus.PENDING).count();
        return (int) Math.round((decided * 100.0) / approvals.size());
    }

    public int computeAccessCompletionPct(Long employeeId) {
        var accessItems = accessRequestRepository.findByEmployeeId(employeeId);
        if (accessItems.isEmpty()) {
            return 100;
        }
        long granted = accessItems.stream().filter(a -> a.getStatus() == AccessStatus.GRANTED).count();
        return (int) Math.round((granted * 100.0) / accessItems.size());
    }

    public void recomputeAndPublish(Long employeeId) {
        int taskPct = computeTaskCompletionPct(employeeId);
        int approvalPct = computeApprovalCompletionPct(employeeId);
        int accessPct = computeAccessCompletionPct(employeeId);
        completionEventProducer.publishCompletionUpdated(employeeId, taskPct, approvalPct, accessPct);
    }

}
