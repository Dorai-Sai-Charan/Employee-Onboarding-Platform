package com.eop.auth.kafka;

import java.util.HashMap;
import java.util.Map;
import com.eop.auth.entity.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Publishes events for audit-service to consume from Kafka (topic
 * "eop-events") - mirrors the pre-split monolith's NodeIntegrationService
 * pattern exactly (CONTRACTS.md §3.1): try/catch swallow-and-log-warn on
 * failure, never throw back into the caller's transaction. A down Kafka
 * broker must never block or roll back a core MySQL write.
 */
@Slf4j
@Service
public class AuthEventProducer {

    private static final String TOPIC = "eop-events";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public AuthEventProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishPasswordReset(String recipientEmail, String fullName, String newTempPassword) {
        publish("PASSWORD_RESET", Map.of(
                "recipientEmail", recipientEmail,
                "fullName", fullName,
                "newTempPassword", newTempPassword
        ));
    }

    /** actorUserId/actorRole = the HR admin who provisioned the account (targetEmployeeId is always null - this action never targets an employee). */
    public void publishUserCreated(Long actorUserId, Role actorRole, String newUserEmail, Role newUserRole) {
        publishAuditLog(actorUserId, actorRole, "USER_CREATED", null,
                Map.of("newUserEmail", newUserEmail, "newUserRole", newUserRole.name()));
    }

    /** Only ever called when the email matched an existing user (wrong password) - see AuthService#login. Unknown-email failures are just log.warn'd, never published, to preserve the existing anti-enumeration behavior. */
    public void publishLoginFailed(Long actorUserId, Role actorRole) {
        publishAuditLog(actorUserId, actorRole, "LOGIN_FAILED", null, Map.of("reason", "INVALID_PASSWORD"));
    }

    private void publishAuditLog(Long actorUserId, Role actorRole, String action, Long targetEmployeeId, Map<String, Object> details) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("actorUserId", actorUserId);
        payload.put("actorRole", actorRole.name());
        payload.put("action", action);
        payload.put("targetEmployeeId", targetEmployeeId);
        payload.put("details", details == null ? Map.of() : details);
        publish("AUDIT_LOG", payload);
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
