package com.eop.workflow.kafka;

import java.util.HashMap;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Publishes to the NEW "employee-completion-events" topic (CONTRACTS.md §3.2) -
 * internal-only, audit-service does not consume this. employee-service consumes
 * it to keep its cached employees.status / *_completion_pct columns accurate
 * without a synchronous cross-service call on every read.
 */
@Slf4j
@Service
public class CompletionEventProducer {

    private static final String TOPIC = "employee-completion-events";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public CompletionEventProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishCompletionUpdated(Long employeeId, int taskCompletionPct, int approvalCompletionPct, int accessCompletionPct) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("employeeId", employeeId);
        payload.put("taskCompletionPct", taskCompletionPct);
        payload.put("approvalCompletionPct", approvalCompletionPct);
        payload.put("accessCompletionPct", accessCompletionPct);
        publish("EMPLOYEE_COMPLETION_UPDATED", payload);
    }

    private void publish(String type, Map<String, Object> payload) {
        try {
            String json = objectMapper.writeValueAsString(Map.of("type", type, "payload", payload));
            kafkaTemplate.send(TOPIC, json);
        } catch (Exception ex) {
            log.warn("Failed to publish {} event to Kafka: {}", type, ex.getMessage());
        }
    }

}
