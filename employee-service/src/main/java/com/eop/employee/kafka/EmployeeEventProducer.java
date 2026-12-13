package com.eop.employee.kafka;

import java.util.HashMap;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Mirrors today's monolith NodeIntegrationService pattern, scoped to this
 * service. Publishes to topic "eop-events" (consumed only by audit-service) -
 * see CONTRACTS.md §3.1. Never throws back into the caller's transaction: a
 * down Kafka broker must never block or roll back a core MySQL write.
 */
@Slf4j
@Service
public class EmployeeEventProducer {

    private static final String TOPIC = "eop-events";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public EmployeeEventProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void recordAuditLog(Long actorUserId, String actorRole, String action, Long targetEmployeeId, Map<String, Object> details) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("actorUserId", actorUserId);
        payload.put("actorRole", actorRole);
        payload.put("action", action);
        payload.put("targetEmployeeId", targetEmployeeId);
        payload.put("details", details == null ? Map.of() : details);
        publish("AUDIT_LOG", payload);
    }

    public void sendCredentialEmail(String recipientEmail, String fullName, Long employeeId, String tempPassword) {
        publish("CREDENTIAL_EMAIL", Map.of(
                "recipientEmail", recipientEmail,
                "fullName", fullName,
                "employeeId", employeeId,
                "tempPassword", tempPassword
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
