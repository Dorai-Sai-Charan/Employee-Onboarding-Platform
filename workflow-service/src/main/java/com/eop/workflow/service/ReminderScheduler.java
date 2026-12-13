package com.eop.workflow.service;

import java.time.LocalDateTime;
import java.util.List;
import com.eop.workflow.entity.AccessStatus;
import com.eop.workflow.entity.ApprovalStatus;
import com.eop.workflow.entity.Role;
import com.eop.workflow.entity.TaskStatus;
import com.eop.workflow.feign.AuthServiceClient;
import com.eop.workflow.feign.EmployeeRef;
import com.eop.workflow.feign.EmployeeServiceClient;
import com.eop.workflow.feign.UserRef;
import com.eop.workflow.kafka.WorkflowEventProducer;
import com.eop.workflow.repository.AccessRequestRepository;
import com.eop.workflow.repository.ApprovalItemRepository;
import com.eop.workflow.repository.OnboardingTaskRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * FM-09, moved unchanged (48h threshold, same 3 loops): finds tasks/approvals/
 * access requests still pending past the threshold and asks audit-service to
 * notify the role that owns them via the "eop-events" REMINDER event. This
 * service decides *what* is overdue (it owns the domain data); audit-service
 * only handles *sending*.
 *
 * Employee/manager email lookups that used to be in-process (task.getEmployee().
 * getUser().getEmail() / .getManagerUser().getEmail()) are now Feign calls to
 * employee-service's EmployeeRef - note EmployeeRef.managerName() actually
 * carries the manager's email address (see EmployeeRef's javadoc), matching the
 * monolith's existing behavior exactly.
 */
@Slf4j
@Component
public class ReminderScheduler {

    private final OnboardingTaskRepository taskRepository;
    private final ApprovalItemRepository approvalItemRepository;
    private final AccessRequestRepository accessRequestRepository;
    private final EmployeeServiceClient employeeServiceClient;
    private final AuthServiceClient authServiceClient;
    private final WorkflowEventProducer eventProducer;
    private final int pendingThresholdHours;

    public ReminderScheduler(OnboardingTaskRepository taskRepository, ApprovalItemRepository approvalItemRepository,
                              AccessRequestRepository accessRequestRepository, EmployeeServiceClient employeeServiceClient,
                              AuthServiceClient authServiceClient, WorkflowEventProducer eventProducer,
                              @Value("${eop.reminders.pending-threshold-hours}") int pendingThresholdHours) {
        this.taskRepository = taskRepository;
        this.approvalItemRepository = approvalItemRepository;
        this.accessRequestRepository = accessRequestRepository;
        this.employeeServiceClient = employeeServiceClient;
        this.authServiceClient = authServiceClient;
        this.eventProducer = eventProducer;
        this.pendingThresholdHours = pendingThresholdHours;
    }

    @Scheduled(fixedRateString = "${eop.reminders.check-interval-ms}")
    public void sendPendingReminders() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(pendingThresholdHours);
        int sent = 0;

        for (var task : taskRepository.findAll()) {
            if (task.getStatus() != TaskStatus.COMPLETED && task.getCreatedAt().isBefore(cutoff)) {
                EmployeeRef employee = fetchEmployeeOrNull(task.getEmployeeId());
                if (employee == null) {
                    continue;
                }
                String recipientEmail = task.getOwnerRole() == Role.NEW_HIRE ? employee.email() : employee.managerName();
                eventProducer.sendReminder(recipientEmail, task.getOwnerRole(), task.getEmployeeId(),
                        "Task pending: " + task.getTaskName());
                sent++;
            }
        }

        for (var approval : approvalItemRepository.findAll()) {
            if (approval.getStatus() == ApprovalStatus.PENDING && approval.getCreatedAt().isBefore(cutoff)) {
                EmployeeRef employee = fetchEmployeeOrNull(approval.getEmployeeId());
                if (employee == null) {
                    continue;
                }
                eventProducer.sendReminder(employee.managerName(), Role.MANAGER,
                        approval.getEmployeeId(), "Approval pending: " + approval.getTitle());
                sent++;
            }
        }

        List<UserRef> itUsers = authServiceClient.listByRole("IT");
        for (var access : accessRequestRepository.findAll()) {
            if (access.getStatus() == AccessStatus.PENDING && access.getCreatedAt().isBefore(cutoff)) {
                for (UserRef itUser : itUsers) {
                    eventProducer.sendReminder(itUser.email(), Role.IT,
                            access.getEmployeeId(), "Access request pending: " + access.getItemName());
                }
                sent++;
            }
        }

        if (sent > 0) {
            log.info("Reminder sweep dispatched {} reminder(s)", sent);
        }
    }

    /**
     * Not present in the monolith (in-process access could never "fail"), but
     * an unreachable employee-service here shouldn't abort the whole sweep over
     * one bad lookup - the fallback already throws ResourceNotFoundException for
     * write-path callers, so a scheduled background job catches it and moves on.
     */
    private EmployeeRef fetchEmployeeOrNull(Long employeeId) {
        try {
            return employeeServiceClient.getEmployeeById(employeeId);
        } catch (Exception ex) {
            log.warn("Skipping reminder for employee {} - lookup failed: {}", employeeId, ex.getMessage());
            return null;
        }
    }

}
