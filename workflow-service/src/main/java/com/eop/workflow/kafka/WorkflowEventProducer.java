package com.eop.workflow.kafka;

import java.util.HashMap;
import java.util.Map;
import com.eop.workflow.entity.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Publishes to the existing "eop-events" topic, consumed only by audit-service.
 * Mirrors the monolith's NodeIntegrationService pattern exactly (CONTRACTS.md
 * §3.1): publish failures are swallowed and logged as warnings, never thrown -
 * a down Kafka broker must never block or roll back a core MySQL write.
 */
@Slf4j
@Service
public class WorkflowEventProducer {

    private static final String TOPIC = "eop-events";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public WorkflowEventProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void recordAuditLog(Long actorUserId, Role actorRole, String action, Long targetEmployeeId, Map<String, Object> details) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("actorUserId", actorUserId);
        payload.put("actorRole", actorRole.name());
        payload.put("action", action);
        payload.put("targetEmployeeId", targetEmployeeId);
        payload.put("details", details == null ? Map.of() : details);
        publish("AUDIT_LOG", payload);
    }

    public void sendReminder(String recipientEmail, Role recipientRole, Long employeeId, String message) {
        publish("REMINDER", Map.of(
                "recipientEmail", recipientEmail,
                "recipientRole", recipientRole.name(),
                "employeeId", employeeId,
                "message", message
        ));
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
