package com.eop.employee.kafka;

import com.eop.employee.repository.EmployeeRepository;
import com.eop.employee.service.EmployeeService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes the new "employee-completion-events" topic (CONTRACTS.md §3.2,
 * groupId "employee-service") - workflow-service publishes freshly-computed
 * task/approval/access completion percentages here after every status
 * change so this service can keep its cached columns + `status` accurate
 * without a synchronous cross-service call on every GET.
 *
 * The topic is expected to already exist (or be auto-created) on the broker;
 * this consumer does not create it itself - local/dev Kafka defaults to
 * auto.create.topics.enable=true, and topic provisioning for anything beyond
 * that is the ops/startup script's job, not this service's.
 */
@Slf4j
@Component
public class CompletionEventConsumer {

    private final EmployeeRepository employeeRepository;
    private final EmployeeService employeeService;
    private final ObjectMapper objectMapper;

    public CompletionEventConsumer(EmployeeRepository employeeRepository, EmployeeService employeeService, ObjectMapper objectMapper) {
        this.employeeRepository = employeeRepository;
        this.employeeService = employeeService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "employee-completion-events", groupId = "employee-service")
    public void onMessage(String message) {
        try {
            JsonNode root = objectMapper.readTree(message);
            String type = root.path("type").asText();
            if (!"EMPLOYEE_COMPLETION_UPDATED".equals(type)) {
                return;
            }

            JsonNode payload = root.path("payload");
            Long employeeId = payload.path("employeeId").asLong();
            int taskPct = payload.path("taskCompletionPct").asInt();
            int approvalPct = payload.path("approvalCompletionPct").asInt();
            int accessPct = payload.path("accessCompletionPct").asInt();

            employeeRepository.findById(employeeId).ifPresentOrElse(employee -> {
                employee.setTaskCompletionPct(taskPct);
                employee.setApprovalCompletionPct(approvalPct);
                employee.setAccessCompletionPct(accessPct);
                employeeService.recomputeStatus(employee);
                employeeRepository.save(employee);
            }, () -> log.warn("EMPLOYEE_COMPLETION_UPDATED received for unknown employeeId {}", employeeId));
        } catch (Exception ex) {
            log.warn("Failed to process employee-completion-events message: {}", ex.getMessage());
        }
    }

}
