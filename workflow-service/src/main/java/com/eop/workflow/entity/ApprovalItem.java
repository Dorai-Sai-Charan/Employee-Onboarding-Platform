package com.eop.workflow.entity;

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

@Entity
@Table(name = "approval_items")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApprovalItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "approval_id")
    private Long approvalId;

    // Cross-service boundary: employee-service owns `employees` - plain FK column.
    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    // Cross-service boundary: auth-service owns `users` - plain FK column.
    @Column(name = "manager_user_id", nullable = false)
    private Long managerUserId;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApprovalStatus status = ApprovalStatus.PENDING;

    private String comment;

    @Column(name = "decided_date")
    private LocalDateTime decidedDate;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

}
