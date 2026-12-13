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
@Table(name = "access_requests")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AccessRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "access_id")
    private Long accessId;

    // Cross-service boundary: employee-service owns `employees` - plain FK column.
    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "item_name", nullable = false)
    private String itemName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccessStatus status = AccessStatus.PENDING;

    // Cross-service boundary: auth-service owns `users` - plain FK column.
    // No lookup needed to populate it - it's set directly from the
    // gateway-derived AuthenticatedUser.userId() at grant time.
    @Column(name = "granted_by_user_id")
    private Long grantedByUserId;

    @Column(name = "granted_date")
    private LocalDateTime grantedDate;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

}
