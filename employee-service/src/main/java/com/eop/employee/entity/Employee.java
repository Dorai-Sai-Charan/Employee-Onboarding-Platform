package com.eop.employee.entity;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * No @OneToOne/@ManyToOne to a User entity here - employee-service does not
 * own the `users` table (auth-service does) and cross-schema JPA relationships
 * would defeat the whole point of the service split. userId/managerUserId are
 * plain FK columns resolved via AuthServiceClient (Feign) whenever a response
 * needs the actual email/role.
 */
@Entity
@Table(name = "employees")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "employee_id")
    private Long employeeId;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String department;

    @Column(name = "manager_user_id", nullable = false)
    private Long managerUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EmployeeStatus status = EmployeeStatus.NOT_STARTED;

    @Column(name = "profile_completion_pct", nullable = false)
    private int profileCompletionPct = 0;

    // Cached copies of workflow-service-owned completion percentages, kept in
    // sync via the "employee-completion-events" Kafka topic (see
    // CompletionEventConsumer) instead of a live cross-service query on every
    // read. Default 100 matches the existing "empty category = 100%" semantics
    // for a brand-new employee with no tasks/approvals/access-requests yet.
    //
    // columnDefinition is required here, not just the Java field initializer:
    // a Java default only applies to objects constructed in this JVM. On a
    // database that already has employee rows from before these columns
    // existed, Hibernate's ddl-auto=update issues a plain
    // "ADD COLUMN ... INT NOT NULL" if columnDefinition doesn't say
    // otherwise - and MySQL then backfills existing rows with its own
    // implicit default for INT (0), not this entity's 100. That mismatch
    // was found via end-to-end testing against a database with pre-existing
    // employees: they came back with taskCompletionPct=0 instead of 100
    // until their first real task/approval/access event corrected it.
    @Column(name = "task_completion_pct", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 100")
    private int taskCompletionPct = 100;

    @Column(name = "approval_completion_pct", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 100")
    private int approvalCompletionPct = 100;

    @Column(name = "access_completion_pct", nullable = false, columnDefinition = "INT NOT NULL DEFAULT 100")
    private int accessCompletionPct = 100;

    private String phone;
    private String address;

    @Column(name = "emergency_contact_name")
    private String emergencyContactName;

    @Column(name = "emergency_contact_phone")
    private String emergencyContactPhone;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

}
